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

// Only a hint to show the button: the server is the authority (role, 30-minute window, balances).
export const canOfferReversal = (
  transaction: Pick<Transaction, 'status' | 'type' | 'sourceWalletId'> | null | undefined,
  walletId: string | null | undefined,
  role: Role | string | undefined
): boolean => {
  if (!transaction || transaction.status !== 'COMPLETED') return false;
  if (!['DEPOSIT', 'TRANSFER', 'WITHDRAWAL'].includes(transaction.type)) return false;
  if (role === 'ADMIN') return true;
  return transaction.type !== 'DEPOSIT' && transaction.sourceWalletId === walletId;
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
