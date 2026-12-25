import api from './api';
import type {
  AuthResponse,
  BalanceSummary,
  DepositPayload,
  Inbox,
  Page,
  TransferLimits,
  WalletKey,
  Recipient,
  RegisterPayload,
  Transaction,
  TransactionFilters,
  TransferPayload,
  Wallet,
  WithdrawPayload,
} from '../types';
import i18n from '../i18n';

// The session is held by HttpOnly cookies the browser manages; none of these calls handle a token.
export const authService = {
  login: async (email: string, password: string): Promise<AuthResponse> => {
    const response = await api.post('/auth/login', { email, password });
    return response.data;
  },

  register: async (userData: RegisterPayload): Promise<AuthResponse> => {
    const response = await api.post('/auth/register', userData);
    return response.data;
  },

  // Who is signed in (the page cannot read the cookie). Rejects with 401 when nobody is.
  me: async (): Promise<AuthResponse> => {
    const response = await api.get('/auth/me');
    return response.data;
  },

  logout: async (): Promise<void> => {
    try {
      // Revokes the session on the server and makes it clear the cookies.
      await api.post('/auth/logout');
    } catch (error) {
      // API down or session already gone: still sign out locally.
      console.warn(i18n.t('errors.sessionRevokeFailed'), (error as Error).message);
    }
  }
};

export const walletService = {
  getWalletByUserId: async (userId: string): Promise<Wallet> => {
    const response = await api.get(`/wallets/user/${userId}`);
    return response.data;
  },

  // Who a wallet number belongs to (name partly hidden), to confirm before transferring.
  lookupRecipient: async (number: string): Promise<Recipient> => {
    const response = await api.get('/wallets/lookup', { params: { number } });
    return response.data;
  },

  // Admin only.
  list: async (page = 0, size = 20): Promise<Page<Wallet & { userFullName: string }>> => {
    const response = await api.get('/wallets', { params: { page, size } });
    return response.data;
  },

  setBlocked: async (walletId: string, blocked: boolean): Promise<void> => {
    await api.post(`/wallets/${walletId}/${blocked ? 'block' : 'activate'}`);
  },

  getWalletById: async (walletId: string): Promise<Wallet> => {
    const response = await api.get(`/wallets/${walletId}`);
    return response.data;
  }
};

// Money-moving calls accept an optional Idempotency-Key: retrying with the same key (and the
// same payload) returns the original result instead of moving money twice.
const idempotencyConfig = (idempotencyKey?: string) =>
  idempotencyKey ? { headers: { 'Idempotency-Key': idempotencyKey } } : undefined;

export const transactionService = {
  deposit: async (data: DepositPayload, idempotencyKey?: string): Promise<Transaction> => {
    const response = await api.post('/transactions/deposit', data, idempotencyConfig(idempotencyKey));
    return response.data;
  },

  withdraw: async (data: WithdrawPayload, idempotencyKey?: string): Promise<Transaction> => {
    const response = await api.post('/transactions/withdraw', data, idempotencyConfig(idempotencyKey));
    return response.data;
  },

  transfer: async (data: TransferPayload, idempotencyKey?: string): Promise<Transaction> => {
    const response = await api.post('/transactions/transfer', data, idempotencyConfig(idempotencyKey));
    return response.data;
  },

  getLimits: async (): Promise<TransferLimits> => {
    const response = await api.get('/transactions/limits');
    return response.data;
  },

  canDeposit: async (): Promise<boolean> => {
    const response = await api.get('/transactions/deposit-permission');
    return response.data.allowed;
  },

  requestReversal: async (transactionId: string): Promise<Transaction> => {
    const response = await api.post(`/transactions/${transactionId}/reversal-request`);
    return response.data;
  },

  answerReversal: async (transactionId: string, answer: 'approve' | 'reject'): Promise<Transaction> => {
    const response = await api.post(`/transactions/${transactionId}/reversal-request/${answer}`);
    return response.data;
  },

  // filters: { type, status, from, to, search } - all optional; empty values are not sent.
  getTransactions: async (
    walletId: string,
    page = 0,
    size = 20,
    filters: TransactionFilters = {}
  ): Promise<Page<Transaction>> => {
    const params: Record<string, string | number> = { page, size };
    Object.entries(filters).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') params[key] = value;
    });
    const response = await api.get(`/transactions/wallet/${walletId}`, { params });
    return response.data;
  },

  getBalanceSummary: async (walletId: string): Promise<BalanceSummary> => {
    const response = await api.get(`/transactions/wallet/${walletId}/balance`);
    return response.data;
  },

  reverseTransaction: async (transactionId: string): Promise<Transaction> => {
    const response = await api.post(`/transactions/${transactionId}/reverse`);
    return response.data;
  }
};

export const accountService = {
  forgotPassword: async (email: string): Promise<void> => {
    await api.post('/auth/forgot-password', { email });
  },
  resetPassword: async (token: string, password: string): Promise<void> => {
    await api.post('/auth/reset-password', { token, password });
  },
  verifyEmail: async (token: string): Promise<void> => {
    await api.post('/auth/verify-email', { token });
  },
  resendVerification: async (): Promise<void> => {
    await api.post('/auth/resend-verification');
  },
  changePassword: async (currentPassword: string, password: string): Promise<void> => {
    await api.post('/auth/change-password', { currentPassword, password });
  },
};

export const keyService = {
  list: async (): Promise<WalletKey[]> => (await api.get('/wallet-keys')).data,
  create: async (type: WalletKey['type']): Promise<WalletKey> =>
    (await api.post('/wallet-keys', null, { params: { type } })).data,
  remove: async (id: string): Promise<void> => {
    await api.delete(`/wallet-keys/${id}`);
  },
};

export const notificationService = {
  inbox: async (): Promise<Inbox> => (await api.get('/notifications')).data,
  markAllRead: async (): Promise<void> => {
    await api.post('/notifications/read');
  },
};
