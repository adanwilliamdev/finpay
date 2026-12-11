import React, { createContext, useState, useEffect, useCallback } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { authService } from '../services/auth';
import { setSessionExpiredHandler } from '../services/api';

export const AuthContext = createContext();

const userFromResponse = (response) => ({
  userId: response.userId,
  email: response.email,
  fullName: response.fullName,
  role: response.role,
});

export const AuthProvider = ({ children }) => {
  const queryClient = useQueryClient();
  const [user, setUser] = useState(null);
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

  const startSession = (response) => {
    setUser(userFromResponse(response));
    return response;
  };

  const login = async (email, password) => startSession(await authService.login(email, password));

  const register = async (userData) => startSession(await authService.register(userData));

  const logout = async () => {
    try {
      await authService.logout();
    } finally {
      clearSession();
    }
  };

  const value = {
    user,
    login,
    register,
    logout,
    isAuthenticated: !!user,
    loading,
  };

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};
