import React, { createContext, useState, useEffect, useCallback, useRef } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { authService } from '../services/auth';
import { decodeJwtPayload, isTokenExpired, msUntilExpiry } from '../utils/jwt';

export const AuthContext = createContext();

// setTimeout stores its delay in a 32-bit integer: larger values fire immediately.
const MAX_TIMEOUT_MS = 2 ** 31 - 1;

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
  const expiryTimer = useRef(null);

  const clearSession = useCallback(() => {
    clearTimeout(expiryTimer.current);
    authService.setAuthToken(null);
    queryClient.clear();
    setUser(null);
  }, [queryClient]);

  // Drops the session as soon as the token expires, instead of waiting for a request to fail with 401.
  const scheduleExpiry = useCallback(
    (payload) => {
      clearTimeout(expiryTimer.current);
      expiryTimer.current = setTimeout(clearSession, Math.min(msUntilExpiry(payload), MAX_TIMEOUT_MS));
    },
    [clearSession]
  );

  useEffect(() => {
    const token = authService.getAuthToken();
    if (token) {
      try {
        const payload = decodeJwtPayload(token);
        if (isTokenExpired(payload)) {
          // Nothing to revoke on the server: the token is already dead.
          authService.setAuthToken(null);
        } else {
          setUser({
            userId: payload.sub,
            email: payload.email,
            fullName: payload.fullName,
            role: payload.role,
          });
          scheduleExpiry(payload);
        }
      } catch (error) {
        console.error('Error loading user:', error);
        authService.setAuthToken(null);
      }
    }
    setLoading(false);
    return () => clearTimeout(expiryTimer.current);
  }, [scheduleExpiry]);

  const startSession = (response) => {
    authService.setAuthToken(response.token);
    setUser(userFromResponse(response));
    try {
      scheduleExpiry(decodeJwtPayload(response.token));
    } catch (error) {
      console.warn('Could not read the token expiry:', error.message);
    }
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
