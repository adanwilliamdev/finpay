import axios, { type InternalAxiosRequestConfig } from 'axios';
import api, { setSessionExpiredHandler } from './api';

// Replaces the network: each call is answered by `respond(config)` and recorded.
type Reply = { status?: number; data?: unknown };
type Responder = (config: InternalAxiosRequestConfig, calls: InternalAxiosRequestConfig[]) => Reply | Promise<Reply>;

const installServer = (respond: Responder) => {
  const calls: InternalAxiosRequestConfig[] = [];
  api.defaults.adapter = async (config) => {
    calls.push(config);
    const { status = 200, data = {} } = await respond(config, calls);
    const response = { data, status, statusText: String(status), headers: {}, config, request: {} };
    if (status >= 400) {
      throw new axios.AxiosError(`HTTP ${status}`, axios.AxiosError.ERR_BAD_REQUEST, config, null, response);
    }
    return response;
  };
  return calls;
};

const urls = (calls: InternalAxiosRequestConfig[]) => calls.map((c) => `${c.method} ${c.url}`);

describe('api client', () => {
  const expired = vi.fn();

  beforeEach(() => {
    expired.mockClear();
    setSessionExpiredHandler(expired);
  });

  afterAll(() => setSessionExpiredHandler(null));

  it('sends cookies and the CSRF header name, and never an Authorization header', async () => {
    const calls = installServer(() => ({ data: { ok: true } }));

    await api.get('/wallets/1');

    expect(calls[0].withCredentials).toBe(true);
    expect(calls[0].xsrfHeaderName).toBe('X-XSRF-TOKEN');
    expect(calls[0].headers.Authorization).toBeUndefined();
  });

  it('refreshes the session on a 401 and replays the request', async () => {
    let walletCalls = 0;
    const calls = installServer((config) => {
      if (config.url === '/wallets/1') {
        walletCalls += 1;
        return walletCalls === 1 ? { status: 401 } : { data: { id: '1' } };
      }
      return { data: {} }; // /auth/refresh
    });

    const response = await api.get('/wallets/1');

    expect(response.data).toEqual({ id: '1' });
    expect(urls(calls)).toEqual(['get /wallets/1', 'post /auth/refresh', 'get /wallets/1']);
    expect(expired).not.toHaveBeenCalled();
  });

  it('shares one refresh between simultaneous 401s (the refresh token is single-use)', async () => {
    const seen: Record<string, number> = {};
    const calls = installServer((config) => {
      if (config.url === '/auth/refresh') return { data: {} };
      const url = config.url as string;
      seen[url] = (seen[url] || 0) + 1;
      return seen[url] === 1 ? { status: 401 } : { data: { url: config.url } };
    });

    await Promise.all([api.get('/a'), api.get('/b'), api.get('/c')]);

    expect(calls.filter((c) => c.url === '/auth/refresh')).toHaveLength(1);
  });

  it('ends the session when the refresh itself is refused', async () => {
    installServer((config) => (config.url === '/wallets/1' || config.url === '/auth/refresh' ? { status: 401 } : {}));

    await expect(api.get('/wallets/1')).rejects.toMatchObject({ response: { status: 401 } });

    expect(expired).toHaveBeenCalledTimes(1);
  });

  it('ends the session when the replayed request is refused again', async () => {
    installServer((config) => (config.url === '/auth/refresh' ? { data: {} } : { status: 401 }));

    await expect(api.get('/wallets/1')).rejects.toMatchObject({ response: { status: 401 } });

    expect(expired).toHaveBeenCalledTimes(1);
  });

  it('does not treat a wrong password as an expired session', async () => {
    const calls = installServer(() => ({ status: 401, data: { message: 'Invalid email or password' } }));

    await expect(api.post('/auth/login', { email: 'a', password: 'b' })).rejects.toMatchObject({
      response: { status: 401 },
    });

    expect(urls(calls)).toEqual(['post /auth/login']);
    expect(expired).not.toHaveBeenCalled();
  });

  describe('CSRF cookie guard', () => {
    const clearXsrfCookie = () => {
      document.cookie = 'XSRF-TOKEN=; Max-Age=0; Path=/';
    };
    afterEach(clearXsrfCookie);

    it('fetches the XSRF cookie before a write that would go out without it', async () => {
      clearXsrfCookie();
      const calls = installServer((config) => {
        if (config.url === '/actuator/health') document.cookie = 'XSRF-TOKEN=abc; Path=/';
        return { data: {} };
      });

      await api.post('/transactions/1/reverse');

      expect(urls(calls)).toEqual(['get /actuator/health', 'post /transactions/1/reverse']);
    });

    it('does not fetch it when the cookie is already there, nor for reads', async () => {
      document.cookie = 'XSRF-TOKEN=abc; Path=/';
      const calls = installServer(() => ({ data: {} }));

      await api.post('/transactions/1/reverse');
      clearXsrfCookie();
      await api.get('/wallets/1');

      expect(urls(calls)).toEqual(['post /transactions/1/reverse', 'get /wallets/1']);
    });

    it('shares one fetch between simultaneous writes', async () => {
      clearXsrfCookie();
      const calls = installServer(() => ({ data: {} }));

      await Promise.all([api.post('/transactions/1/reverse'), api.post('/transactions/2/reverse')]);

      expect(calls.filter((c) => c.url === '/actuator/health')).toHaveLength(1);
    });
  });

  it('leaves other errors alone', async () => {
    const calls = installServer(() => ({ status: 429 }));

    await expect(api.post('/auth/login', {})).rejects.toMatchObject({ response: { status: 429 } });
    expect(calls).toHaveLength(1);
  });
});
