// Shapes of the API payloads the frontend relies on. Money amounts that the backend serialises
// as BigDecimal arrive as JSON numbers, but amounts SENT to the API are decimal strings (see
// utils/money.ts) so no binary floating point ever touches a monetary value on the way out.

export type Role = 'USER' | 'ADMIN';

export interface SessionUser {
  userId: string;
  email: string;
  fullName: string;
  role: Role;
  emailVerified?: boolean;
}

/** Response of login / register / me. */
export type AuthResponse = SessionUser & Record<string, unknown>;

export interface RegisterPayload {
  fullName: string;
  email: string;
  password: string;
  documentNumber?: string;
}

export interface Wallet {
  id: string;
  walletNumber: string;
  balance: number | string;
  currency: string;
  status: string;
  createdAt: string;
}

export interface BalanceSummary {
  totalBalance: number;
  totalDeposits: number;
  totalWithdrawals: number;
  totalTransfersIn: number;
  totalTransfersOut: number;
  totalTransactions: number;
}

export type TransactionType = 'DEPOSIT' | 'WITHDRAWAL' | 'TRANSFER' | 'REVERSAL';
export type TransactionStatus = 'COMPLETED' | 'PENDING' | 'FAILED' | 'REVERSED';

export interface Transaction {
  id: string;
  transactionId: string;
  type: TransactionType;
  status: TransactionStatus;
  amount: number | string;
  description?: string | null;
  sourceWalletId?: string | null;
  destinationWalletId?: string | null;
  createdAt: string;
  reversalRequestStatus?: 'PENDING' | 'APPROVED' | 'REJECTED' | null;
}

export interface Recipient {
  walletNumber: string;
  ownerName: string;
}

export interface Page<T> {
  content: T[];
  totalElements: number;
}

export interface TransactionFilters {
  type?: string;
  status?: string;
  search?: string;
  from?: string;
  to?: string;
}

/** `amount` is a decimal string with exactly two fraction digits, e.g. "1250.50". */
export interface MoneyMovementPayload {
  amount: string;
  description?: string;
}

export interface TransferPayload extends MoneyMovementPayload {
  sourceWalletId: string;
  destinationWalletId: string;
}

export type DepositPayload = MoneyMovementPayload & { walletId: string };
export type WithdrawPayload = MoneyMovementPayload & { walletId: string };

export interface WalletKey {
  id: string;
  type: 'EMAIL' | 'DOCUMENT' | 'RANDOM';
  value: string;
}

export interface NotificationItem {
  id: string;
  type: 'TRANSFER_RECEIVED' | 'REVERSAL_REQUESTED' | 'REVERSAL_APPROVED' | 'REVERSAL_REJECTED';
  amount: number;
  actorName: string;
  readAt: string | null;
  createdAt: string;
}

export interface Inbox {
  unread: number;
  items: NotificationItem[];
}

export interface TransferLimits {
  night: boolean;
  perTransfer: number;
  total: number;
  used: number;
}
