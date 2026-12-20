import { render, screen, waitFor, act } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from './AuthContext';
import { useAuth } from '../hooks/useAuth';
import { authService } from '../services/auth';
import { setSessionExpiredHandler } from '../services/api';

vi.mock('../services/auth', () => ({
  authService: { me: vi.fn(), login: vi.fn(), register: vi.fn(), logout: vi.fn() },
}));
vi.mock('../services/api', () => ({ setSessionExpiredHandler: vi.fn() }));

const mockedAuth = vi.mocked(authService);
const mockedSetHandler = vi.mocked(setSessionExpiredHandler);

const Probe = () => {
  const { loading, isAuthenticated, user, login, logout } = useAuth();
  if (loading) return <p>loading</p>;
  return (
    <div>
      <p>{isAuthenticated ? `in:${user?.fullName}` : 'out'}</p>
      <button onClick={() => login('a@b.c', 'pw')}>login</button>
      <button onClick={logout}>logout</button>
    </div>
  );
};

const renderProvider = () =>
  render(
    <QueryClientProvider client={new QueryClient()}>
      <AuthProvider>
        <Probe />
      </AuthProvider>
    </QueryClientProvider>
  );

describe('AuthProvider', () => {
  beforeEach(() => vi.clearAllMocks());

  it('restores the session by asking the server who is signed in', async () => {
    mockedAuth.me.mockResolvedValue({ userId: 'u1', email: 'j@x.com', fullName: 'João Conceição', role: 'USER' });
    renderProvider();
    expect(await screen.findByText('in:João Conceição')).toBeInTheDocument();
  });

  it('shows the signed-out state when the server answers 401', async () => {
    mockedAuth.me.mockRejectedValue({ response: { status: 401 } });
    renderProvider();
    expect(await screen.findByText('out')).toBeInTheDocument();
  });

  it('never stores anything in localStorage', async () => {
    mockedAuth.me.mockRejectedValue({ response: { status: 401 } });
    mockedAuth.login.mockResolvedValue({ userId: 'u1', email: 'a@b.c', fullName: 'Ana', role: 'USER' });
    renderProvider();
    await screen.findByText('out');

    await act(async () => {
      screen.getByText('login').click();
    });

    expect(await screen.findByText('in:Ana')).toBeInTheDocument();
    expect(localStorage.length).toBe(0);
  });

  it('clears the session on logout', async () => {
    mockedAuth.me.mockResolvedValue({ userId: 'u1', email: 'a@b.c', fullName: 'Ana', role: 'USER' });
    mockedAuth.logout.mockResolvedValue(undefined);
    renderProvider();
    await screen.findByText('in:Ana');

    await act(async () => {
      screen.getByText('logout').click();
    });

    await waitFor(() => expect(screen.getByText('out')).toBeInTheDocument());
  });

  it('drops the user when the API client reports the session expired', async () => {
    mockedAuth.me.mockResolvedValue({ userId: 'u1', email: 'a@b.c', fullName: 'Ana', role: 'USER' });
    renderProvider();
    await screen.findByText('in:Ana');

    const handler = mockedSetHandler.mock.calls.find(([fn]) => typeof fn === 'function')![0]!;
    act(() => handler());

    expect(await screen.findByText('out')).toBeInTheDocument();
  });
});
