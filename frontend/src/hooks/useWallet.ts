import { useCallback } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { walletService, transactionService } from '../services/auth';
import { useAuth } from './useAuth';
import type { BalanceSummary } from '../types';

export const walletKeys = {
  wallet: (userId: string | undefined) => ['wallet', userId] as const,
  balance: (walletId: string | undefined) => ['balance', walletId] as const,
};

type ApiError = { response?: { data?: { message?: string } }; message?: string } | null;
const errorMessage = (error: ApiError): string | null =>
  error?.response?.data?.message || error?.message || null;

// Wallet and balance are cached by React Query: every component calling useWallet() shares
// one request instead of each firing its own, and failed loads expose a retryable error.
export const useWallet = () => {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const userId = user?.userId;

  const walletQuery = useQuery({
    queryKey: walletKeys.wallet(userId),
    queryFn: () => walletService.getWalletByUserId(userId as string),
    enabled: !!userId,
  });
  const walletId = walletQuery.data?.id;

  const balanceQuery = useQuery({
    queryKey: walletKeys.balance(walletId),
    queryFn: () => transactionService.getBalanceSummary(walletId as string),
    enabled: !!walletId,
  });

  // Refetches wallet + balance and resolves with the fresh balance summary.
  const refreshBalance = useCallback(async (): Promise<BalanceSummary | undefined> => {
    if (!walletId) return undefined;
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: walletKeys.wallet(userId) }),
      queryClient.invalidateQueries({ queryKey: walletKeys.balance(walletId) }),
    ]);
    return queryClient.getQueryData<BalanceSummary>(walletKeys.balance(walletId));
  }, [queryClient, userId, walletId]);

  return {
    wallet: walletQuery.data ?? null,
    balance: balanceQuery.data ?? null,
    loading: walletQuery.isPending || (walletQuery.isSuccess && balanceQuery.isPending),
    error: errorMessage(walletQuery.error as ApiError) || errorMessage(balanceQuery.error as ApiError),
    refreshBalance,
    loadWallet: refreshBalance,
  };
};
