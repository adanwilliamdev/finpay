import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider } from './AuthContext';
import { useAuth } from '../hooks/useAuth';

const TOKEN_KEY = process.env.REACT_APP_TOKEN_KEY || 'finpay_token';

const makeToken = (payload) => {
  const utf8 = unescape(encodeURIComponent(JSON.stringify(payload)));
  const body = btoa(utf8).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `header.${body}.signature`;
};

const Probe = () => {
  const { loading, isAuthenticated, user } = useAuth();
  if (loading) return <p>loading</p>;
  return <p>{isAuthenticated ? `in:${user.fullName}` : 'out'}</p>;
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
  beforeEach(() => localStorage.clear());

  it('restores the session from a valid token', async () => {
    const exp = Math.floor(Date.now() / 1000) + 3600;
    localStorage.setItem(TOKEN_KEY, makeToken({ sub: 'u1', fullName: 'João Conceição', exp }));
    renderProvider();
    expect(await screen.findByText('in:João Conceição')).toBeInTheDocument();
  });

  it('does not restore an expired token and clears it', async () => {
    const exp = Math.floor(Date.now() / 1000) - 10;
    localStorage.setItem(TOKEN_KEY, makeToken({ sub: 'u1', fullName: 'Ana', exp }));
    renderProvider();
    expect(await screen.findByText('out')).toBeInTheDocument();
    await waitFor(() => expect(localStorage.getItem(TOKEN_KEY)).toBeNull());
  });
});
