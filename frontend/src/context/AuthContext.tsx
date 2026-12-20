import { createContext, useState, useEffect, useCallback, type ReactNode } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { authService } from '../services/auth';
import { setSessionExpiredHandler } from '../services/api';
import type { AuthResponse, RegisterPayload, SessionUser } from '../types';

export interface AuthContextValue {
  user: SessionUser | null;
  login: (email: string, password: string) => Promise<AuthResponse>;
  register: (userData: RegisterPayload) => Promise<AuthResponse>;
  logout: () => Promise<void>;
  isAuthenticated: boolean;
  loading: boolean;
}

export const AuthContext = createContext<AuthContextValue | undefined>(undefined);

const userFromResponse = (response: AuthResponse): SessionUser => ({
  userId: response.userId,
  email: response.email,
  fullName: response.fullName,
  role: response.role,
});

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<SessionUser | null>(null);
  const [loading, setLoading] = useState(true);

  const clearSession = useCallback(() => {
    queryClient.clear();
    setUser(null);
  }, [queryClient]);

  useEffect(() => {
    let cancelled = false;

    // When a refresh fails the session is over: drop the user, and ProtectedRoute sends them to /login.
    setSessionExpiredHandler(clearSession);

    // The tokens are HttpOnly cookies, invisible to JavaScript, so ask the server who we are.
    // An expired access token is renewed transparently by the API client before this resolves.
    authService
      .me()
      .then((response) => {
        if (!cancelled) setUser(userFromResponse(response));
      })
      .catch(() => {
        // Not signed in: nothing to restore.
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });

    return () => {
      cancelled = true;
      setSessionExpiredHandler(null);
    };
  }, [clearSession]);

  const startSession = (response: AuthResponse): AuthResponse => {
    setUser(userFromResponse(response));
    return response;
  };

  const login = async (email: string, password: string) =>
    startSession(await authService.login(email, password));

  const register = async (userData: RegisterPayload) =>
    startSession(await authService.register(userData));

  const logout = async () => {
    try {
      await authService.logout();
    } finally {
      clearSession();
    }
  };

  const value: AuthContextValue = {
    user,
    login,
    register,
    logout,
    isAuthenticated: !!user,
    loading,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};
