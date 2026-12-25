import React from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ForgotPassword, ResetPassword, VerifyEmail } from './Auth/RecoveryPages';
import AccountPage from './Account/AccountPage';
import AdminPanel from './Admin/AdminPanel';
import WalletKeys from './Wallet/WalletKeys';
import NotificationBell from './Common/NotificationBell';
import ExportButtons from './Transactions/ExportButtons';
import { accountService, keyService, notificationService, transactionService, walletService } from '../services/auth';

vi.mock('react-toastify', () => ({ toast: { success: vi.fn(), error: vi.fn(), warn: vi.fn() } }));
vi.mock('../hooks/useAuth', () => ({
  useAuth: () => ({ user: { userId: 'U1', role: 'ADMIN', emailVerified: false } }),
}));
vi.mock('../services/auth', () => ({
  accountService: {
    forgotPassword: vi.fn(), resetPassword: vi.fn(), verifyEmail: vi.fn(),
    resendVerification: vi.fn(), changePassword: vi.fn(),
  },
  keyService: { list: vi.fn(), create: vi.fn(), remove: vi.fn() },
  notificationService: { inbox: vi.fn(), markAllRead: vi.fn() },
  transactionService: { getTransactions: vi.fn(), deposit: vi.fn() },
  walletService: { list: vi.fn(), setBlocked: vi.fn() },
}));

const show = (element) =>
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter>{element}</MemoryRouter>
    </QueryClientProvider>
  );
const click = (name) => userEvent.click(screen.getByRole('button', { name }));

beforeEach(() => {
  vi.clearAllMocks();
  window.location.hash = '#tok';
});

it('asks for a reset link without saying whether the account exists', async () => {
  show(<ForgotPassword />);
  await userEvent.type(screen.getByLabelText(/e-mail/i), 'a@b.com');
  await click('Enviar link');
  expect(await screen.findByText(/Se o e-mail estiver cadastrado/)).toBeInTheDocument();
  expect(accountService.forgotPassword).toHaveBeenCalledWith('a@b.com');
});

it('resets with the token from the fragment, only with a strong password', async () => {
  show(<ResetPassword />);
  const field = screen.getByLabelText('Nova senha');
  await userEvent.type(field, 'fraca');
  await click('Salvar senha');
  expect(accountService.resetPassword).not.toHaveBeenCalled();
  await userEvent.clear(field);
  await userEvent.type(field, 'Forte@123');
  await click('Salvar senha');
  expect(accountService.resetPassword).toHaveBeenCalledWith('tok', 'Forte@123');
});

it('verifies the e-mail only on click', async () => {
  show(<VerifyEmail />);
  expect(accountService.verifyEmail).not.toHaveBeenCalled();
  await click('Confirmar meu e-mail');
  expect(await screen.findByText('E-mail confirmado!')).toBeInTheDocument();
});

it('changes the password and resends the verification', async () => {
  show(<AccountPage />);
  await click('Reenviar');
  await userEvent.type(screen.getByLabelText('Senha atual'), 'Antiga@123');
  await userEvent.type(screen.getByLabelText('Nova senha'), 'Nova@1234');
  await click('Salvar senha');
  expect(accountService.resendVerification).toHaveBeenCalled();
  expect(accountService.changePassword).toHaveBeenCalledWith('Antiga@123', 'Nova@1234');
});

it('lists, creates and removes keys', async () => {
  keyService.list.mockResolvedValue([{ id: 'k1', type: 'RANDOM', value: 'abc' }]);
  show(<WalletKeys />);
  expect(await screen.findByText(/abc/)).toBeInTheDocument();
  await click('Excluir');
  await click('Usar meu e-mail');
  expect(keyService.remove).toHaveBeenCalledWith('k1');
  expect(keyService.create).toHaveBeenCalledWith('EMAIL');
});

it('shows notifications and marks them read on close', async () => {
  notificationService.inbox.mockResolvedValue({
    unread: 1,
    items: [{ id: 'n1', type: 'TRANSFER_RECEIVED', amount: 10, actorName: 'Ana', readAt: null,
      createdAt: '2026-12-01T10:00:00Z' }],
  });
  show(<NotificationBell />);
  await screen.findByText('1');
  await click('Notificações');
  expect(screen.getByText(/Você recebeu .*10,00 de Ana/)).toBeInTheDocument();
  await userEvent.keyboard('{Escape}');
  await waitFor(() => expect(notificationService.markAllRead).toHaveBeenCalled());
});

it('lets an admin block a wallet and deposit into it', async () => {
  walletService.list.mockResolvedValue({
    totalElements: 1,
    content: [{ id: 'W9', walletNumber: 'WP9', userFullName: 'Bia', balance: 5, status: 'ACTIVE' }],
  });
  vi.spyOn(window, 'confirm').mockReturnValue(true);
  show(<AdminPanel />);
  await screen.findByText('Bia');
  await click('Bloquear');
  expect(walletService.setBlocked).toHaveBeenCalledWith('W9', true);

  await waitFor(() => expect(screen.getByRole('button', { name: 'Depositar' })).toBeEnabled());
  await click('Depositar');
  await userEvent.type(screen.getByLabelText(/valor/i), '25,5');
  await click('Confirmar depósito');
  expect(transactionService.deposit).toHaveBeenCalledWith({ walletId: 'W9', amount: '25.50' }, expect.any(String));
});

it('downloads the filtered statement as CSV', async () => {
  transactionService.getTransactions.mockResolvedValue({
    totalElements: 1,
    content: [{ id: 't', transactionId: 'TXN', type: 'TRANSFER', status: 'COMPLETED', amount: 3,
      sourceWalletId: 'W1', destinationWalletId: 'W2', createdAt: '2026-12-01T10:00:00Z' }],
  });
  URL.createObjectURL = vi.fn(() => 'blob:x');
  URL.revokeObjectURL = vi.fn();
  const download = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
  show(<ExportButtons walletId="W1" filters={{ type: 'TRANSFER' }} />);
  await click('Baixar CSV');
  await waitFor(() => expect(download).toHaveBeenCalled());
  expect(transactionService.getTransactions).toHaveBeenCalledWith('W1', 0, 100, { type: 'TRANSFER' });
});
