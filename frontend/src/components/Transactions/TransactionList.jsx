import React, { useState, useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-toastify';
import { useWallet } from '../../hooks/useWallet';
import { useAuth } from '../../hooks/useAuth';
import { transactionService } from '../../services/auth';
import { startOfDayIso, endOfDayExclusiveIso } from '../../utils/transactions';
import TransactionItem from './TransactionItem';
import ExportButtons from './ExportButtons';
import {
  Paper,
  Typography,
  Box,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TablePagination,
  IconButton,
  LinearProgress,
  TextField,
  InputAdornment,
  Select,
  MenuItem,
  FormControl,
  InputLabel,
  Button,
} from '@mui/material';
import { Search, Refresh } from '@mui/icons-material';

const SEARCH_DEBOUNCE_MS = 400;

const useDebounced = (value, delay) => {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const id = setTimeout(() => setDebounced(value), delay);
    return () => clearTimeout(id);
  }, [value, delay]);
  return debounced;
};

const errorMessage = (error, fallback) => error?.response?.data?.message || fallback;

const TransactionList = () => {
  const { t } = useTranslation();
  const { wallet, refreshBalance } = useWallet();
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const walletId = wallet?.id;

  const [page, setPage] = useState(0);
  const [rowsPerPage, setRowsPerPage] = useState(10);
  const [searchTerm, setSearchTerm] = useState('');
  const [type, setType] = useState('');
  const [status, setStatus] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [reversingId, setReversingId] = useState(null);

  const search = useDebounced(searchTerm.trim(), SEARCH_DEBOUNCE_MS);
  const invalidRange = !!fromDate && !!toDate && fromDate > toDate;

  // Filters are applied by the server, so pagination and totals always match what is shown.
  const filters = {
    type,
    status,
    search,
    from: startOfDayIso(fromDate),
    to: endOfDayExclusiveIso(toDate),
  };
  const queryKey = ['transactions', walletId, page, rowsPerPage, filters];

  const { data, isFetching, isError, error, refetch } = useQuery({
    queryKey,
    queryFn: () => transactionService.getTransactions(walletId, page, rowsPerPage, filters),
    enabled: !!walletId && !invalidRange,
    placeholderData: keepPreviousData,
  });

  const transactions = data?.content || [];
  const total = data?.totalElements || 0;
  const hasFilters = !!(type || status || fromDate || toDate || searchTerm);

  const changeFilter = (setter) => (event) => {
    setter(event.target.value);
    setPage(0);
  };

  const clearFilters = () => {
    setSearchTerm('');
    setType('');
    setStatus('');
    setFromDate('');
    setToDate('');
    setPage(0);
  };

  const calls = {
    reverse: (id) => transactionService.reverseTransaction(id),
    request: (id) => transactionService.requestReversal(id),
    approve: (id) => transactionService.answerReversal(id, 'approve'),
    reject: (id) => transactionService.answerReversal(id, 'reject'),
  };

  const handleAction = async (transaction, action) => {
    if (!window.confirm(t(`transactions.confirm.${action}`, { id: transaction.transactionId }))) return;
    setReversingId(transaction.id);
    try {
      await calls[action](transaction.id);
      toast.success(t(`transactions.done.${action}`));
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['transactions', walletId] }),
        refreshBalance(),
      ]);
    } catch (err) {
      toast.error(errorMessage(err, t('transactions.reverseFailed')));
    } finally {
      setReversingId(null);
    }
  };

  return (
    <Box>
      <Box display="flex" justifyContent="space-between" alignItems="center" mb={3}>
        <Typography variant="h4">{t('transactions.title')}</Typography>
        <ExportButtons walletId={walletId} filters={filters} />
        <IconButton onClick={() => refetch()} aria-label={t('transactions.refreshAria')}>
          <Refresh />
        </IconButton>
      </Box>

      <Paper sx={{ p: 2, mb: 3 }}>
        <Box display="flex" gap={2} flexWrap="wrap" alignItems="center">
          <TextField
            placeholder={t('transactions.searchPlaceholder')}
            size="small"
            value={searchTerm}
            onChange={changeFilter(setSearchTerm)}
            inputProps={{ 'aria-label': t('transactions.searchAria'), maxLength: 100 }}
            InputProps={{
              startAdornment: (
                <InputAdornment position="start">
                  <Search />
                </InputAdornment>
              ),
            }}
            sx={{ flex: 1, minWidth: 220 }}
          />

          <FormControl size="small" sx={{ minWidth: 150 }}>
            <InputLabel id="type-filter-label">{t('transactions.type')}</InputLabel>
            <Select labelId="type-filter-label" value={type} onChange={changeFilter(setType)} label={t('transactions.type')}>
              <MenuItem value="">{t('transactions.allTypes')}</MenuItem>
              <MenuItem value="DEPOSIT">{t('transactions.typeFilter.DEPOSIT')}</MenuItem>
              <MenuItem value="WITHDRAWAL">{t('transactions.typeFilter.WITHDRAWAL')}</MenuItem>
              <MenuItem value="TRANSFER">{t('transactions.typeFilter.TRANSFER')}</MenuItem>
              <MenuItem value="REVERSAL">{t('transactions.typeFilter.REVERSAL')}</MenuItem>
            </Select>
          </FormControl>

          <FormControl size="small" sx={{ minWidth: 150 }}>
            <InputLabel id="status-filter-label">{t('transactions.status')}</InputLabel>
            <Select labelId="status-filter-label" value={status} onChange={changeFilter(setStatus)} label={t('transactions.status')}>
              <MenuItem value="">{t('transactions.allStatuses')}</MenuItem>
              <MenuItem value="COMPLETED">{t('transactions.statusValue.COMPLETED')}</MenuItem>
              <MenuItem value="FAILED">{t('transactions.statusValue.FAILED')}</MenuItem>
              <MenuItem value="REVERSED">{t('transactions.statusValue.REVERSED')}</MenuItem>
              <MenuItem value="PENDING">{t('transactions.statusValue.PENDING')}</MenuItem>
            </Select>
          </FormControl>

          <TextField
            label={t('transactions.from')}
            type="date"
            size="small"
            value={fromDate}
            onChange={changeFilter(setFromDate)}
            InputLabelProps={{ shrink: true }}
            error={invalidRange}
          />
          <TextField
            label={t('transactions.to')}
            type="date"
            size="small"
            value={toDate}
            onChange={changeFilter(setToDate)}
            InputLabelProps={{ shrink: true }}
            error={invalidRange}
            helperText={invalidRange ? t('transactions.invalidRange') : undefined}
          />

          {hasFilters && (
            <Button size="small" onClick={clearFilters}>
              {t('transactions.clearFilters')}
            </Button>
          )}
        </Box>
      </Paper>

      {isFetching && <LinearProgress sx={{ mb: 1 }} />}

      {isError && (
        <Paper sx={{ p: 2, mb: 2 }}>
          <Typography color="error">{errorMessage(error, t('transactions.loadFailed'))}</Typography>
        </Paper>
      )}

      <TableContainer component={Paper}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>{t('transactions.columns.id')}</TableCell>
              <TableCell>{t('transactions.columns.type')}</TableCell>
              <TableCell>{t('transactions.columns.amount')}</TableCell>
              <TableCell>{t('transactions.columns.status')}</TableCell>
              <TableCell>{t('transactions.columns.description')}</TableCell>
              <TableCell>{t('transactions.columns.date')}</TableCell>
              <TableCell />
            </TableRow>
          </TableHead>
          <TableBody>
            {transactions.length === 0 ? (
              <TableRow>
                <TableCell colSpan={7} align="center" sx={{ py: 4 }}>
                  <Typography color="textSecondary">
                    {isFetching ? t('transactions.loading') : t('transactions.empty')}
                  </Typography>
                </TableCell>
              </TableRow>
            ) : (
              transactions.map((transaction) => (
                <TransactionItem
                  key={transaction.id}
                  transaction={transaction}
                  walletId={walletId}
                  role={user?.role}
                  onAction={handleAction}
                  busy={reversingId === transaction.id}
                />
              ))
            )}
          </TableBody>
        </Table>
      </TableContainer>

      <TablePagination
        rowsPerPageOptions={[5, 10, 25, 50]}
        labelRowsPerPage={t('transactions.rowsPerPage')}
        labelDisplayedRows={({ from, to, count }) => t('transactions.displayedRows', { from, to, count })}
        component="div"
        count={total}
        rowsPerPage={rowsPerPage}
        page={page}
        onPageChange={(event, newPage) => setPage(newPage)}
        onRowsPerPageChange={(event) => {
          setRowsPerPage(parseInt(event.target.value, 10));
          setPage(0);
        }}
      />
    </Box>
  );
};

export default TransactionList;
