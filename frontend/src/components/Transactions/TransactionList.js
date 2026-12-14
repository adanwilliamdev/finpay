import React, { useState, useEffect } from 'react';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-toastify';
import { useWallet } from '../../hooks/useWallet';
import { useAuth } from '../../hooks/useAuth';
import { transactionService } from '../../services/auth';
import { startOfDayIso, endOfDayExclusiveIso } from '../../utils/transactions';
import TransactionItem from './TransactionItem';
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

  const handleReverse = async (transaction) => {
    if (!window.confirm(`Reverse transaction ${transaction.transactionId}?`)) return;
    setReversingId(transaction.id);
    try {
      await transactionService.reverseTransaction(transaction.id);
      toast.success('Transaction reversed successfully!');
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['transactions', walletId] }),
        refreshBalance(),
      ]);
    } catch (err) {
      toast.error(errorMessage(err, 'Failed to reverse transaction'));
    } finally {
      setReversingId(null);
    }
  };

  return (
    <Box>
      <Box display="flex" justifyContent="space-between" alignItems="center" mb={3}>
        <Typography variant="h4">Transaction History</Typography>
        <IconButton onClick={() => refetch()} aria-label="Refresh transactions">
          <Refresh />
        </IconButton>
      </Box>

      <Paper sx={{ p: 2, mb: 3 }}>
        <Box display="flex" gap={2} flexWrap="wrap" alignItems="center">
          <TextField
            placeholder="Search by ID or description"
            size="small"
            value={searchTerm}
            onChange={changeFilter(setSearchTerm)}
            inputProps={{ 'aria-label': 'Search transactions', maxLength: 100 }}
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
            <InputLabel id="type-filter-label">Type</InputLabel>
            <Select labelId="type-filter-label" value={type} onChange={changeFilter(setType)} label="Type">
              <MenuItem value="">All types</MenuItem>
              <MenuItem value="DEPOSIT">Deposits</MenuItem>
              <MenuItem value="WITHDRAWAL">Withdrawals</MenuItem>
              <MenuItem value="TRANSFER">Transfers</MenuItem>
              <MenuItem value="REVERSAL">Reversals</MenuItem>
            </Select>
          </FormControl>

          <FormControl size="small" sx={{ minWidth: 150 }}>
            <InputLabel id="status-filter-label">Status</InputLabel>
            <Select labelId="status-filter-label" value={status} onChange={changeFilter(setStatus)} label="Status">
              <MenuItem value="">All statuses</MenuItem>
              <MenuItem value="COMPLETED">Completed</MenuItem>
              <MenuItem value="FAILED">Failed</MenuItem>
              <MenuItem value="REVERSED">Reversed</MenuItem>
              <MenuItem value="PENDING">Pending</MenuItem>
            </Select>
          </FormControl>

          <TextField
            label="From"
            type="date"
            size="small"
            value={fromDate}
            onChange={changeFilter(setFromDate)}
            InputLabelProps={{ shrink: true }}
            error={invalidRange}
          />
          <TextField
            label="To"
            type="date"
            size="small"
            value={toDate}
            onChange={changeFilter(setToDate)}
            InputLabelProps={{ shrink: true }}
            error={invalidRange}
            helperText={invalidRange ? 'End date is before start date' : undefined}
          />

          {hasFilters && (
            <Button size="small" onClick={clearFilters}>
              Clear filters
            </Button>
          )}
        </Box>
      </Paper>

      {isFetching && <LinearProgress sx={{ mb: 1 }} />}

      {isError && (
        <Paper sx={{ p: 2, mb: 2 }}>
          <Typography color="error">{errorMessage(error, 'Failed to load transactions')}</Typography>
        </Paper>
      )}

      <TableContainer component={Paper}>
        <Table>
          <TableHead>
            <TableRow>
              <TableCell>Transaction ID</TableCell>
              <TableCell>Type</TableCell>
              <TableCell>Amount</TableCell>
              <TableCell>Status</TableCell>
              <TableCell>Description</TableCell>
              <TableCell>Date</TableCell>
              <TableCell />
            </TableRow>
          </TableHead>
          <TableBody>
            {transactions.length === 0 ? (
              <TableRow>
                <TableCell colSpan={7} align="center" sx={{ py: 4 }}>
                  <Typography color="textSecondary">
                    {isFetching ? 'Loading...' : 'No transactions found'}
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
                  onReverse={handleReverse}
                  reversing={reversingId === transaction.id}
                />
              ))
            )}
          </TableBody>
        </Table>
      </TableContainer>

      <TablePagination
        rowsPerPageOptions={[5, 10, 25, 50]}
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
