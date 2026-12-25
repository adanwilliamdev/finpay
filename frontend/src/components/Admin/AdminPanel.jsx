import React, { useState } from 'react';
import { Navigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { toast } from 'react-toastify';
import {
  Button, Dialog, DialogActions, DialogContent, DialogTitle, Paper, Table, TableBody, TableCell,
  TableContainer, TableHead, TablePagination, TableRow, TextField, Typography,
} from '@mui/material';
import { useAuth } from '../../hooks/useAuth';
import { transactionService, walletService } from '../../services/auth';
import { formatCurrency } from '../../utils/currencyFormatter';
import { createIdempotencyKeyTracker } from '../../utils/idempotency';
import { isPositiveDecimal, toDecimalString } from '../../utils/money';

const PAGE_SIZE = 20;

// The server enforces the ADMIN role on every call; this screen only hides itself from others.
const AdminPanel = () => {
  const { t } = useTranslation();
  const { user } = useAuth();
  const [page, setPage] = useState(0);
  const [target, setTarget] = useState(null);
  const [amount, setAmount] = useState('');
  const [busy, setBusy] = useState(false);
  const [keys] = useState(createIdempotencyKeyTracker);
  const isAdmin = user?.role === 'ADMIN';
  const { data, refetch } = useQuery({
    queryKey: ['admin-wallets', page],
    queryFn: () => walletService.list(page, PAGE_SIZE),
    enabled: isAdmin,
    placeholderData: keepPreviousData,
  });

  if (!isAdmin) return <Navigate to="/" replace />;

  const run = async (action, success) => {
    setBusy(true);
    try {
      await action();
      toast.success(success);
      await refetch();
    } catch (err) {
      toast.error(err.response?.data?.message || t('admin.failure'));
    } finally {
      setBusy(false);
    }
  };

  const deposit = () => {
    const decimal = toDecimalString(amount);
    if (decimal === undefined || !isPositiveDecimal(decimal)) {
      toast.error(t('validation.amountMin'));
      return;
    }
    const payload = { walletId: target.id, amount: decimal };
    run(async () => {
      await transactionService.deposit(payload, keys.keyFor(payload));
      keys.reset();
      setTarget(null);
      setAmount('');
    }, t('movement.deposit.success'));
  };

  const toggle = (wallet) => {
    const block = wallet.status === 'ACTIVE';
    if (!window.confirm(t(block ? 'admin.confirmBlock' : 'admin.confirmActivate', { number: wallet.walletNumber })))
      return;
    run(() => walletService.setBlocked(wallet.id, block), t('admin.done'));
  };

  return (
    <>
      <Typography variant="h4" gutterBottom>
        {t('admin.title')}
      </Typography>
      <TableContainer component={Paper}>
        <Table>
          <TableHead>
            <TableRow>
              {['owner', 'wallet', 'balance', 'status'].map((c) => (
                <TableCell key={c}>{t(`admin.${c}`)}</TableCell>
              ))}
              <TableCell />
            </TableRow>
          </TableHead>
          <TableBody>
            {data?.content.map((w) => (
              <TableRow key={w.id}>
                <TableCell>{w.userFullName}</TableCell>
                <TableCell>{w.walletNumber}</TableCell>
                <TableCell>{formatCurrency(w.balance)}</TableCell>
                <TableCell>{t(`wallet.statusValue.${w.status}`)}</TableCell>
                <TableCell align="right">
                  <Button size="small" disabled={busy || w.status !== 'ACTIVE'} onClick={() => setTarget(w)}>
                    {t('wallet.deposit')}
                  </Button>
                  {w.status !== 'CLOSED' && (
                    <Button size="small" color="warning" disabled={busy} onClick={() => toggle(w)}>
                      {t(w.status === 'ACTIVE' ? 'admin.block' : 'admin.activate')}
                    </Button>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>
      <TablePagination component="div" count={data?.totalElements ?? 0} page={page} rowsPerPage={PAGE_SIZE}
        rowsPerPageOptions={[PAGE_SIZE]} onPageChange={(e, p) => setPage(p)}
        labelDisplayedRows={({ from, to, count }) => t('transactions.displayedRows', { from, to, count })} />
      <Dialog open={Boolean(target)} onClose={() => setTarget(null)}>
        <DialogTitle>
          {t('wallet.deposit')} · {target?.userFullName}
        </DialogTitle>
        <DialogContent>
          <TextField autoFocus margin="dense" label={t('transfer.amount')} value={amount} inputMode="decimal"
            placeholder="100.00" onChange={(e) => setAmount(e.target.value.replace(',', '.'))} />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setTarget(null)}>{t('common.cancel')}</Button>
          <Button variant="contained" disabled={busy} onClick={deposit}>
            {t('movement.deposit.submit')}
          </Button>
        </DialogActions>
      </Dialog>
    </>
  );
};

export default AdminPanel;
