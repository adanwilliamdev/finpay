import type { Role, Transaction } from '../types';

// Money flows source -> destination; a null side is "outside the system" (deposit has no source,
// withdrawal has no destination). So the direction relative to a wallet only depends on which
// side the wallet is on, whatever the transaction type (this also covers REVERSAL).
export type Direction = 'in' | 'out' | 'neutral';

type TxLike = Pick<Transaction, 'sourceWalletId' | 'destinationWalletId'>;

export const getDirection = (
  transaction: TxLike | null | undefined,
  walletId: string | null | undefined
): Direction => {
  if (!transaction || !walletId) return 'neutral';
  const isSource = transaction.sourceWalletId === walletId;
  const isDestination = transaction.destinationWalletId === walletId;
  if (isDestination && !isSource) return 'in';
  if (isSource && !isDestination) return 'out';
  return 'neutral';
};

export const signedPrefix = (direction: Direction): string =>
  direction === 'in' ? '+' : direction === 'out' ? '-' : '';

export type ReversalAction = 'reverse' | 'request' | 'approve' | 'reject';

// Only a hint to show the buttons: the server is the authority (role, 30-minute window, balances).
// A sender never undoes a transfer alone: they ask, and the recipient (or an admin) answers.
export const reversalActions = (
  transaction:
    | Pick<Transaction, 'status' | 'type' | 'sourceWalletId' | 'destinationWalletId' | 'reversalRequestStatus'>
    | null
    | undefined,
  walletId: string | null | undefined,
  role: Role | string | undefined
): ReversalAction[] => {
  if (!transaction || transaction.status !== 'COMPLETED') return [];
  const { type, reversalRequestStatus: request } = transaction;
  if (!['DEPOSIT', 'TRANSFER', 'WITHDRAWAL'].includes(type)) return [];
  const isAdmin = role === 'ADMIN';
  const actions: ReversalAction[] = isAdmin ? ['reverse'] : [];
  if (type === 'TRANSFER') {
    if (request === 'PENDING' && transaction.destinationWalletId === walletId) {
      actions.push('approve', 'reject');
    } else if (!request && !isAdmin && transaction.sourceWalletId === walletId) {
      actions.push('request');
    }
  } else if (!isAdmin && type === 'WITHDRAWAL' && transaction.sourceWalletId === walletId) {
    actions.push('reverse');
  }
  return actions;
};

// Local calendar day -> ISO instant. `to` is exclusive on the server, so an end date covers
// the whole day by sending the start of the next one.
export const startOfDayIso = (yyyyMmDd: string | undefined): string | undefined => {
  if (!yyyyMmDd) return undefined;
  const [y, m, d] = yyyyMmDd.split('-').map(Number);
  return new Date(y, m - 1, d).toISOString();
};

export const endOfDayExclusiveIso = (yyyyMmDd: string | undefined): string | undefined => {
  if (!yyyyMmDd) return undefined;
  const [y, m, d] = yyyyMmDd.split('-').map(Number);
  return new Date(y, m - 1, d + 1).toISOString();
};
