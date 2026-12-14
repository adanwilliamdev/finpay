import api from './api';

// The session is held by HttpOnly cookies the browser manages; none of these calls handle a token.
export const authService = {
  login: async (email, password) => {
    const response = await api.post('/auth/login', { email, password });
    return response.data;
  },

  register: async (userData) => {
    const response = await api.post('/auth/register', userData);
    return response.data;
  },

  // Who is signed in (the page cannot read the cookie). Rejects with 401 when nobody is.
  me: async () => {
    const response = await api.get('/auth/me');
    return response.data;
  },

  logout: async () => {
    try {
      // Revokes the session on the server and makes it clear the cookies.
      await api.post('/auth/logout');
    } catch (error) {
      // API down or session already gone: still sign out locally.
      console.warn('Could not revoke the session on the server:', error.message);
    }
  }
};

export const walletService = {
  getWalletByUserId: async (userId) => {
    const response = await api.get(`/wallets/user/${userId}`);
    return response.data;
  },

  getWalletById: async (walletId) => {
    const response = await api.get(`/wallets/${walletId}`);
    return response.data;
  }
};

// Money-moving calls accept an optional Idempotency-Key: retrying with the same key (and the
// same payload) returns the original result instead of moving money twice.
const idempotencyConfig = (idempotencyKey) =>
  idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined;

export const transactionService = {
  deposit: async (data, idempotencyKey) => {
    const response = await api.post('/transactions/deposit', data, idempotencyConfig(idempotencyKey));
    return response.data;
  },

  withdraw: async (data, idempotencyKey) => {
    const response = await api.post('/transactions/withdraw', data, idempotencyConfig(idempotencyKey));
    return response.data;
  },

  transfer: async (data, idempotencyKey) => {
    const response = await api.post('/transactions/transfer', data, idempotencyConfig(idempotencyKey));
    return response.data;
  },

  // filters: { type, status, from, to, search } - all optional; empty values are not sent.
  getTransactions: async (walletId, page = 0, size = 20, filters = {}) => {
    const params = { page, size };
    Object.entries(filters).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') params[key] = value;
    });
    const response = await api.get(`/transactions/wallet/${walletId}`, { params });
    return response.data;
  },

  getBalanceSummary: async (walletId) => {
    const response = await api.get(`/transactions/wallet/${walletId}/balance`);
    return response.data;
  },

  reverseTransaction: async (transactionId) => {
    const response = await api.post(`/transactions/${transactionId}/reverse`);
    return response.data;
  }
};