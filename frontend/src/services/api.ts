import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios';

const API_URL = import.meta.env.VITE_API_URL || '/api';

// The session lives in HttpOnly cookies set by the backend: JavaScript never sees a token, so
// there is nothing here to read, store or attach. The browser sends the cookies by itself.
const api = axios.create({
  baseURL: API_URL,
  timeout: 30000,
  withCredentials: true,
  // CSRF (double submit): the backend publishes a readable XSRF-TOKEN cookie and expects its
  // value back in this header on every unsafe request. axios does the echo automatically.
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
  headers: {
    'Content-Type': 'application/json',
  },
});

// A 401 from these is an answer, not an expired session: a wrong password must keep the form (and
// its error message) on screen, and a failed refresh must not trigger another refresh.
const AUTH_ENDPOINTS = ['/auth/login', '/auth/register', '/auth/refresh', '/auth/logout', '/auth/forgot-password', '/auth/reset-password',
  '/auth/verify-email'];
const isAuthEndpoint = (url = ''): boolean => AUTH_ENDPOINTS.some((endpoint) => url.includes(endpoint));

// CSRF cookie guard. axios only sends X-XSRF-TOKEN when the XSRF-TOKEN cookie is readable at the
// moment of the call. If it is not (never received, dropped by the browser, cleared since), the
// write goes out without the header and the backend answers 403. Every backend response carries a
// fresh XSRF-TOKEN cookie, so before an unsafe request that would otherwise have none, one cheap
// public GET fetches it. Login/register/refresh/logout are exempt from CSRF and skip this.
const SAFE_METHODS = ['get', 'head', 'options'];
const XSRF_COOKIE = 'XSRF-TOKEN';

const hasXsrfCookie = (): boolean =>
  typeof document !== 'undefined' &&
  document.cookie.split(';').some((cookie) => cookie.trim().startsWith(`${XSRF_COOKIE}=`));

// Concurrent writes share one priming request.
let csrfPriming: Promise<unknown> | null = null;
const primeXsrfCookie = (): Promise<unknown> => {
  if (!csrfPriming) {
    csrfPriming = api
      .get('/actuator/health', { validateStatus: () => true })
      .catch(() => undefined) // if this fails the write goes ahead and the server decides
      .finally(() => {
        csrfPriming = null;
      });
  }
  return csrfPriming;
};

api.interceptors.request.use(async (config) => {
  const method = (config.method || 'get').toLowerCase();
  if (!SAFE_METHODS.includes(method) && !isAuthEndpoint(config.url) && !hasXsrfCookie()) {
    await primeXsrfCookie();
  }
  return config;
});

// Lets the app (AuthProvider) react when the session is really over, without a full page reload.
type SessionExpiredHandler = (() => void) | null;
let sessionExpiredHandler: SessionExpiredHandler = null;
export const setSessionExpiredHandler = (handler: SessionExpiredHandler): void => {
  sessionExpiredHandler = handler;
};

const expireSession = (): void => {
  if (sessionExpiredHandler) {
    sessionExpiredHandler();
  } else if (window.location.pathname !== '/login') {
    window.location.href = '/login';
  }
};

// The access token is short-lived. When it expires the refresh cookie is exchanged for a new one
// (and the refresh token is rotated). Concurrent 401s share ONE refresh: the refresh token is
// single-use, so a second parallel refresh would look like a stolen token and end the session.
let refreshInFlight: Promise<unknown> | null = null;

// Several tabs share the same cookies, so they must not refresh at the same time either.
// Web Locks serialises them; the second tab then sends the already-rotated cookie.
const withCrossTabLock = <T>(task: () => Promise<T>): Promise<T> =>
  typeof navigator !== 'undefined' && navigator.locks?.request
    ? (navigator.locks.request('finpay-refresh', task) as Promise<T>)
    : task();

const refreshSession = (): Promise<unknown> => {
  if (!refreshInFlight) {
    refreshInFlight = withCrossTabLock(() => api.post('/auth/refresh')).finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
};

// Components show their own error messages (including 429 "Too many attempts" from the rate
// limiter), so no toasts here.
api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const config = error.config as (InternalAxiosRequestConfig & { _retried?: boolean }) | undefined;
    const { response } = error;
    if (response?.status !== 401 || !config || isAuthEndpoint(config.url)) {
      return Promise.reject(error);
    }

    if (config._retried) {
      // Fresh tokens were refused as well: the session is over.
      expireSession();
      return Promise.reject(error);
    }

    try {
      await refreshSession();
    } catch {
      expireSession();
      return Promise.reject(error);
    }

    // The 401 came from the security layer, before the request reached any controller, so
    // replaying it cannot apply a money movement twice.
    config._retried = true;
    return api(config);
  }
);

export default api;
