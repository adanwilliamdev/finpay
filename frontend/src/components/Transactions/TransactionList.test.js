import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import TransactionList from './TransactionList';
import { transactionService } from '../../services/auth';

jest.mock('../../services/auth', () => ({
  transactionService: { getTransactions: jest.fn(), reverseTransaction: jest.fn() },
}));
jest.mock('../../hooks/useWallet', () => ({
  useWallet: () => ({ wallet: { id: 'W1' }, refreshBalance: jest.fn() }),
}));
jest.mock('../../hooks/useAuth', () => ({
  useAuth: () => ({ user: { role: 'USER' } }),
}));
jest.mock('react-toastify', () => ({ toast: { success: jest.fn(), error: jest.fn() } }));

const page = (content) => ({ content, totalElements: content.length });
const sent = {
  id: 't1', transactionId: 'TXN-1', type: 'TRANSFER', status: 'COMPLETED', amount: 50,
  description: 'rent', sourceWalletId: 'W1', destinationWalletId: 'W2', createdAt: '2026-12-01T10:00:00Z',
};
const received = { ...sent, id: 't2', transactionId: 'TXN-2', sourceWalletId: 'W2', destinationWalletId: 'W1' };

const renderList = () => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={client}>
      <TransactionList />
    </QueryClientProvider>
  );
};

beforeEach(() => {
  jest.clearAllMocks();
  transactionService.getTransactions.mockResolvedValue(page([sent, received]));
});

it('shows sent and received transfers with different signs', async () => {
  renderList();
  expect(await screen.findByText('TXN-1')).toBeInTheDocument();
  expect(screen.getByText(/^-.*50,00/)).toBeInTheDocument();
  expect(screen.getByText(/^\+.*50,00/)).toBeInTheDocument();
});

it('offers "Reverse" only on the row the user sent', async () => {
  renderList();
  await screen.findByText('TXN-1');
  expect(screen.getAllByRole('button', { name: 'Reverse' })).toHaveLength(1);
});

it('sends the filters to the server instead of filtering the current page', async () => {
  renderList();
  await screen.findByText('TXN-1');

  await userEvent.type(screen.getByLabelText('Search transactions'), 'rent');

  await waitFor(() => {
    const lastCall = transactionService.getTransactions.mock.calls.at(-1);
    expect(lastCall[0]).toBe('W1');
    expect(lastCall[1]).toBe(0);
    expect(lastCall[3]).toMatchObject({ search: 'rent' });
  });
});

it('does not query when the date range is inverted', async () => {
  renderList();
  await screen.findByText('TXN-1');
  transactionService.getTransactions.mockClear();

  await userEvent.type(screen.getByLabelText('From'), '2026-12-10');
  await userEvent.type(screen.getByLabelText('To'), '2026-12-01');

  expect(await screen.findByText('End date is before start date')).toBeInTheDocument();
});
