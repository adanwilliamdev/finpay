import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import MoneyForm from './MoneyForm';
import { transactionService } from '../../services/auth';

vi.mock('react-toastify', () => ({ toast: { success: vi.fn() } }));
vi.mock('../../services/auth', () => ({
  transactionService: { deposit: vi.fn(), withdraw: vi.fn(), canDeposit: vi.fn() },
}));
vi.mock('../../hooks/useWallet', () => ({
  useWallet: () => ({ wallet: { id: 'W1', balance: 100 }, refreshBalance: vi.fn() }),
}));

const renderForm = (kind) =>
  render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter>
        <MoneyForm kind={kind} />
      </MemoryRouter>
    </QueryClientProvider>
  );

it('withdraws from the own wallet with an exact decimal string and an idempotency key', async () => {
  transactionService.withdraw.mockResolvedValue({});
  renderForm('withdraw');

  await userEvent.type(screen.getByLabelText(/valor/i), '12,5');
  await userEvent.click(screen.getByRole('button', { name: 'Confirmar saque' }));

  await waitFor(() =>
    expect(transactionService.withdraw).toHaveBeenCalledWith(
      { walletId: 'W1', amount: '12.50', description: undefined },
      expect.any(String)
    )
  );
});

it('explains that deposits are restricted instead of showing a form that would fail', async () => {
  transactionService.canDeposit.mockResolvedValue(false);
  renderForm('deposit');

  expect(await screen.findByText(/apenas para administradores/)).toBeInTheDocument();
});
