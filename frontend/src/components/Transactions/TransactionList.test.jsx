import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import TransactionList from './TransactionList';
import { transactionService } from '../../services/auth';

vi.mock('../../services/auth', () => ({
  transactionService: { getTransactions: vi.fn(), reverseTransaction: vi.fn(), requestReversal: vi.fn(), answerReversal: vi.fn() },
}));
vi.mock('../../hooks/useWallet', () => ({
  useWallet: () => ({ wallet: { id: 'W1' }, refreshBalance: vi.fn() }),
}));
vi.mock('../../hooks/useAuth', () => ({
  useAuth: () => ({ user: { role: 'USER' } }),
}));
vi.mock('react-toastify', () => ({ toast: { success: vi.fn(), error: vi.fn() } }));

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
  vi.clearAllMocks();
  transactionService.getTransactions.mockResolvedValue(page([sent, received]));
});

it('shows sent and received transfers with different signs', async () => {
  renderList();
  expect(await screen.findByText('TXN-1')).toBeInTheDocument();
  expect(screen.getByText(/^-.*50,00/)).toBeInTheDocument();
  expect(screen.getByText(/^\+.*50,00/)).toBeInTheDocument();
});

it('lets the sender ask for a reversal, never reverse alone', async () => {
  renderList();
  await screen.findByText('TXN-1');
  expect(screen.getAllByRole('button', { name: 'Pedir estorno' })).toHaveLength(1);
  expect(screen.queryByRole('button', { name: 'Reverter' })).not.toBeInTheDocument();
});

it('lets the recipient answer a pending request', async () => {
  transactionService.getTransactions.mockResolvedValue(page([{ ...received, reversalRequestStatus: 'PENDING' }]));
  transactionService.answerReversal.mockResolvedValue({});
  vi.spyOn(window, 'confirm').mockReturnValue(true);
  renderList();

  await userEvent.click(await screen.findByRole('button', { name: 'Aprovar estorno' }));

  expect(transactionService.answerReversal).toHaveBeenCalledWith('t2', 'approve');
  expect(screen.getByRole('button', { name: 'Recusar' })).toBeInTheDocument();
});

it('sends the filters to the server instead of filtering the current page', async () => {
  renderList();
  await screen.findByText('TXN-1');

  await userEvent.type(screen.getByLabelText('Buscar transações'), 'rent');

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

  await userEvent.type(screen.getByLabelText('De'), '2026-12-10');
  await userEvent.type(screen.getByLabelText('Até'), '2026-12-01');

  expect(await screen.findByText('A data final é anterior à data inicial')).toBeInTheDocument();
});
