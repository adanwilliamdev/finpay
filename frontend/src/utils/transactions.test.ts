import type { Transaction } from '../types';
import {
  getDirection,
  signedPrefix,
  reversalActions,
  startOfDayIso,
  endOfDayExclusiveIso,
} from './transactions';

const tx = (over: Partial<Transaction> = {}): Transaction =>
  ({ status: 'COMPLETED', type: 'TRANSFER', sourceWalletId: 'A', destinationWalletId: 'B', ...over }) as Transaction;

describe('getDirection', () => {
  it('is "out" for the sender and "in" for the recipient of a transfer', () => {
    expect(getDirection(tx(), 'A')).toBe('out');
    expect(getDirection(tx(), 'B')).toBe('in');
  });

  it('treats deposits as in, withdrawals as out and reversals by the side of the wallet', () => {
    expect(getDirection(tx({ type: 'DEPOSIT', sourceWalletId: null }), 'B')).toBe('in');
    expect(getDirection(tx({ type: 'WITHDRAWAL', destinationWalletId: null }), 'A')).toBe('out');
    expect(getDirection(tx({ type: 'REVERSAL', sourceWalletId: 'B', destinationWalletId: 'A' }), 'A')).toBe('in');
  });

  it('is neutral without enough information', () => {
    expect(getDirection(null, 'A')).toBe('neutral');
    expect(getDirection(tx(), undefined)).toBe('neutral');
    expect(getDirection(tx(), 'Z')).toBe('neutral');
  });

  it('maps directions to a sign', () => {
    expect(signedPrefix('in')).toBe('+');
    expect(signedPrefix('out')).toBe('-');
    expect(signedPrefix('neutral')).toBe('');
  });
});

describe('reversalActions', () => {
  it('lets the sender only ask, and the recipient only answer a pending request', () => {
    expect(reversalActions(tx(), 'A', 'USER')).toEqual(['request']);
    expect(reversalActions(tx(), 'B', 'USER')).toEqual([]);
    expect(reversalActions(tx({ reversalRequestStatus: 'PENDING' }), 'B', 'USER')).toEqual(['approve', 'reject']);
    expect(reversalActions(tx({ reversalRequestStatus: 'PENDING' }), 'A', 'USER')).toEqual([]);
    expect(reversalActions(tx({ reversalRequestStatus: 'REJECTED' }), 'A', 'USER')).toEqual([]);
  });

  it('keeps direct reversal for own withdrawals and for admins', () => {
    const withdrawal = tx({ type: 'WITHDRAWAL', destinationWalletId: null });
    expect(reversalActions(withdrawal, 'A', 'USER')).toEqual(['reverse']);
    expect(reversalActions(tx({ type: 'DEPOSIT', sourceWalletId: null }), 'B', 'ADMIN')).toEqual(['reverse']);
    expect(reversalActions(tx({ type: 'DEPOSIT', sourceWalletId: null }), 'B', 'USER')).toEqual([]);
    expect(reversalActions(tx({ status: 'REVERSED' }), 'A', 'ADMIN')).toEqual([]);
    expect(reversalActions(tx({ type: 'REVERSAL' }), 'A', 'ADMIN')).toEqual([]);
  });
});

describe('day boundaries', () => {
  it('sends local midnight, and the next midnight for the (exclusive) end', () => {
    expect(startOfDayIso('2026-12-01')).toBe(new Date(2026, 11, 1).toISOString());
    expect(endOfDayExclusiveIso('2026-12-01')).toBe(new Date(2026, 11, 2).toISOString());
    expect(endOfDayExclusiveIso('2026-12-31')).toBe(new Date(2027, 0, 1).toISOString());
  });

  it('returns undefined for empty input', () => {
    expect(startOfDayIso('')).toBeUndefined();
    expect(endOfDayExclusiveIso(undefined)).toBeUndefined();
  });
});
