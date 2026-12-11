import React from 'react';
import { render, screen, waitFor, act } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from './AuthContext';
import { useAuth } from '../hooks/useAuth';
import { authService } from '../services/auth';
import { setSessionExpiredHandler } from '../services/api';

jest.mock('../services/auth', () => ({
  authService: { me: jest.fn(), login: jest.fn(), register: jest.fn(), logout: jest.fn() },
}));
jest.mock('../services/api', () => ({ setSessionExpiredHandler: jest.fn() }));

const Probe = () => {
  const { loading, isAuthenticated, user, login, logout } = useAuth();
  if (loading) return <p>loading</p>;
  return (
    <div>
      <p>{isAuthenticated ? `in:${user.fullName}` : 'out'}</p>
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
  beforeEach(() => jest.clearAllMocks());

  it('restores the session by asking the server who is signed in', async () => {
    authService.me.mockResolvedValue({ userId: 'u1', email: 'j@x.com', fullName: 'João Conceição', role: 'USER' });
    renderProvider();
    expect(await screen.findByText('in:João Conceição')).toBeInTheDocument();
  });

  it('shows the signed-out state when the server answers 401', async () => {
    authService.me.mockRejectedValue({ response: { status: 401 } });
    renderProvider();
    expect(await screen.findByText('out')).toBeInTheDocument();
  });

  it('never stores anything in localStorage', async () => {
    authService.me.mockRejectedValue({ response: { status: 401 } });
    authService.login.mockResolvedValue({ userId: 'u1', email: 'a@b.c', fullName: 'Ana', role: 'USER' });
    renderProvider();
    await screen.findByText('out');

    await act(async () => {
      screen.getByText('login').click();
    });

    expect(await screen.findByText('in:Ana')).toBeInTheDocument();
    expect(localStorage.length).toBe(0);
  });

  it('clears the session on logout', async () => {
    authService.me.mockResolvedValue({ userId: 'u1', email: 'a@b.c', fullName: 'Ana', role: 'USER' });
    authService.logout.mockResolvedValue(undefined);
    renderProvider();
    await screen.findByText('in:Ana');

    await act(async () => {
      screen.getByText('logout').click();
    });

    await waitFor(() => expect(screen.getByText('out')).toBeInTheDocument());
  });

  it('drops the user when the API client reports the session expired', async () => {
    authService.me.mockResolvedValue({ userId: 'u1', email: 'a@b.c', fullName: 'Ana', role: 'USER' });
    renderProvider();
    await screen.findByText('in:Ana');

    const handler = setSessionExpiredHandler.mock.calls.find(([fn]) => typeof fn === 'function')[0];
    act(() => handler());

    expect(await screen.findByText('out')).toBeInTheDocument();
  });
});
