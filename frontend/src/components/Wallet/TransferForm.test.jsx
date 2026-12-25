import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import TransferForm from './TransferForm';
import { transactionService, walletService } from '../../services/auth';

const mockNavigate = vi.fn();
vi.mock('react-router-dom', async () => ({
  ...(await vi.importActual('react-router-dom')),
  useNavigate: () => mockNavigate,
}));
vi.mock('react-toastify', () => ({ toast: { success: vi.fn(), error: vi.fn() } }));
vi.mock('../../services/auth', () => ({
  transactionService: { transfer: vi.fn(), getLimits: vi.fn() },
  walletService: { lookupRecipient: vi.fn() },
}));

const refreshBalance = vi.fn();
vi.mock('../../hooks/useWallet', () => ({
  useWallet: () => ({ wallet: { id: 'W1', walletNumber: 'WP0001', balance: 5000 }, refreshBalance }),
}));

const fill = async ({ destination = 'WP0002', amount } = {}) => {
  if (destination) await userEvent.type(screen.getByLabelText(/número da carteira de destino/i), destination);
  if (amount) await userEvent.type(screen.getByLabelText(/valor \(r\$\)/i), amount);
};
const review = () => userEvent.click(screen.getByRole('button', { name: 'Continuar' }));
const confirm = async () =>
  userEvent.click(await screen.findByRole('button', { name: 'Confirmar transferência' }));
const submit = async () => {
  await review();
  await confirm();
};

const renderForm = () =>
  render(
    <MemoryRouter>
      <TransferForm />
    </MemoryRouter>
  );

beforeEach(() => {
  vi.clearAllMocks();
  transactionService.transfer.mockResolvedValue({ id: 't1' });
  refreshBalance.mockResolvedValue(undefined);
  transactionService.getLimits.mockResolvedValue({ night: false, perTransfer: 5000, total: 10000, used: 0 });
  walletService.lookupRecipient.mockResolvedValue({ walletNumber: 'WP0002', ownerName: 'Maria S.' });
});

describe('TransferForm', () => {
  it('sends the amount as an exact decimal string, never as a float', async () => {
    renderForm();
    await fill({ amount: '1234,50' });
    await submit();

    await waitFor(() => expect(transactionService.transfer).toHaveBeenCalledTimes(1));
    const [payload, idempotencyKey] = transactionService.transfer.mock.calls[0];
    expect(payload).toEqual({
      sourceWalletId: 'W1',
      destinationWalletId: 'WP0002',
      amount: '1234.50',
      description: 'Transferência',
    });
    expect(typeof payload.amount).toBe('string');
    expect(idempotencyKey).toEqual(expect.any(String));
  });

  it('keeps cents exact where parseFloat would not (0,10 + 0,20 style values)', async () => {
    renderForm();
    await fill({ amount: '0,30' });
    await submit();

    await waitFor(() => expect(transactionService.transfer).toHaveBeenCalled());
    expect(transactionService.transfer.mock.calls[0][0].amount).toBe('0.30');
  });

  it('refuses to submit without a destination or an amount', async () => {
    renderForm();
    await review();

    expect(await screen.findByText('O número da carteira de destino é obrigatório')).toBeInTheDocument();
    expect(screen.getByText('O valor é obrigatório')).toBeInTheDocument();
    expect(transactionService.transfer).not.toHaveBeenCalled();
  });

  it('refuses a zero amount', async () => {
    renderForm();
    await fill({ amount: '0' });
    await review();

    expect(await screen.findByText('O valor mínimo é R$ 0,01')).toBeInTheDocument();
    expect(transactionService.transfer).not.toHaveBeenCalled();
  });

  it('shows the server message and retries with the SAME idempotency key', async () => {
    transactionService.transfer
      .mockRejectedValueOnce({ response: { data: { message: 'Saldo insuficiente' } } })
      .mockResolvedValueOnce({ id: 't1' });
    renderForm();
    await fill({ amount: '10' });

    await submit();
    expect(await screen.findByText('Saldo insuficiente')).toBeInTheDocument();
    await confirm();

    await waitFor(() => expect(transactionService.transfer).toHaveBeenCalledTimes(2));
    const [first, second] = transactionService.transfer.mock.calls;
    expect(second[1]).toBe(first[1]);
  });

  it('confirms the transfer, refreshes the balance and goes back to the dashboard', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      renderForm();
      await fill({ amount: '25,5' });
      await submit();

      expect(await screen.findByText('Transferência concluída!')).toBeInTheDocument();
      expect(screen.getByText(/R\$\s25,50/)).toBeInTheDocument();
      expect(refreshBalance).toHaveBeenCalledTimes(1);

      await vi.advanceTimersByTimeAsync(3000);
      expect(mockNavigate).toHaveBeenCalledWith('/');
    } finally {
      vi.useRealTimers();
    }
  });

  it('shows who will receive and sends nothing until the user confirms', async () => {
    renderForm();
    await fill({ amount: '10' });
    await review();

    expect(await screen.findByText('Maria S.')).toBeInTheDocument();
    expect(transactionService.transfer).not.toHaveBeenCalled();
  });
});
