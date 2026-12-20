import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import Dashboard from './Dashboard';
import { transactionService } from '../../services/auth';

vi.mock('../../services/auth', () => ({
  transactionService: { getTransactions: vi.fn() },
}));
// recharts needs real layout (ResizeObserver, sizes) that jsdom does not have.
vi.mock('./TransactionChart', () => ({
  default: ({ data }) => <div data-testid="chart">{data.length} pontos</div>,
}));

const mockUseWallet = vi.fn();
vi.mock('../../hooks/useWallet', () => ({ useWallet: () => mockUseWallet() }));
vi.mock('../../hooks/useAuth', () => ({
  useAuth: () => ({ user: { fullName: 'Ana Souza', role: 'USER' } }),
}));

const balance = { totalBalance: 1500, totalDeposits: 3000, totalWithdrawals: 1000, totalTransactions: 7 };
const deposit = {
  id: 't1', transactionId: 'TXN-1', type: 'DEPOSIT', amount: 200, description: 'salário',
  createdAt: '2026-12-01T10:00:00Z',
};
const withdrawal = { ...deposit, id: 't2', transactionId: 'TXN-2', type: 'WITHDRAWAL', amount: 50, description: null };

const renderDashboard = () =>
  render(
    <MemoryRouter>
      <Dashboard />
    </MemoryRouter>
  );

beforeEach(() => {
  vi.clearAllMocks();
  mockUseWallet.mockReturnValue({
    wallet: { id: 'W1' },
    balance,
    loading: false,
    refreshBalance: vi.fn().mockResolvedValue(balance),
  });
  transactionService.getTransactions.mockResolvedValue({ content: [deposit, withdrawal], totalElements: 2 });
});

describe('Dashboard', () => {
  it('greets the user by first name and shows the balance figures in BRL', async () => {
    renderDashboard();

    expect(await screen.findByText('Olá, Ana!')).toBeInTheDocument();
    expect(screen.getAllByText(/1\.500,00/).length).toBeGreaterThan(0); // total + available
    expect(screen.getByText(/3\.000,00/)).toBeInTheDocument();
    expect(screen.getByText(/1\.000,00/)).toBeInTheDocument();
    expect(screen.getByText('7')).toBeInTheDocument();
    // 3000 of 4000 moved are deposits
    expect(screen.getByText('75% da movimentação total')).toBeInTheDocument();
  });

  it('lists the 5 most recent transactions with sign and translated type', async () => {
    renderDashboard();

    expect(await screen.findByText('salário')).toBeInTheDocument();
    expect(screen.getByText(/^\+.*200,00/)).toBeInTheDocument();
    // No description: falls back to the translated type.
    expect(screen.getByText('Saque')).toBeInTheDocument();
    expect(screen.getByText(/^-.*50,00/)).toBeInTheDocument();
    expect(transactionService.getTransactions).toHaveBeenCalledWith('W1', 0, 5);
    expect(await screen.findByTestId('chart')).toHaveTextContent('2 pontos');
  });

  it('refreshes the balance and the recent transactions on demand', async () => {
    const refreshBalance = vi.fn().mockResolvedValue(balance);
    mockUseWallet.mockReturnValue({ wallet: { id: 'W1' }, balance, loading: false, refreshBalance });
    renderDashboard();
    await screen.findByText('salário');
    transactionService.getTransactions.mockClear();

    await userEvent.click(screen.getByRole('button', { name: 'Atualizar' }));

    await waitFor(() => expect(refreshBalance).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(transactionService.getTransactions).toHaveBeenCalledTimes(1));
  });

  it('keeps working when the recent transactions fail to load', async () => {
    const errorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});
    transactionService.getTransactions.mockRejectedValue(new Error('boom'));
    renderDashboard();

    expect(await screen.findByText('Olá, Ana!')).toBeInTheDocument();
    await waitFor(() => expect(errorSpy).toHaveBeenCalled());
    expect(screen.queryByText('Transações recentes')).not.toBeInTheDocument();
    errorSpy.mockRestore();
  });

  it('shows only a spinner while the wallet is loading', () => {
    mockUseWallet.mockReturnValue({ wallet: null, balance: null, loading: true, refreshBalance: vi.fn() });
    renderDashboard();

    expect(screen.getByRole('progressbar')).toBeInTheDocument();
    expect(screen.queryByText('Olá, Ana!')).not.toBeInTheDocument();
    expect(transactionService.getTransactions).not.toHaveBeenCalled();
  });
});
