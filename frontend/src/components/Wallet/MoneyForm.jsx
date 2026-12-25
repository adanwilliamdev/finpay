import React, { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'react-toastify';
import CurrencyInput from 'react-currency-input-field';
import { Alert, Box, Button, CircularProgress, Paper, TextField, Typography } from '@mui/material';
import { useWallet } from '../../hooks/useWallet';
import { transactionService } from '../../services/auth';
import { formatCurrency } from '../../utils/currencyFormatter';
import { createIdempotencyKeyTracker } from '../../utils/idempotency';
import { isPositiveDecimal, toDecimalString } from '../../utils/money';
import './currency-input.css';

// Deposit and withdrawal share one form: same fields, same rules, a different endpoint.
const MoneyForm = ({ kind }) => {
  const { t } = useTranslation();
  const { wallet, refreshBalance } = useWallet();
  const queryClient = useQueryClient();
  const [amount, setAmount] = useState('');
  const [description, setDescription] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [version, setVersion] = useState(0);
  const keys = useRef(null);
  if (keys.current === null) keys.current = createIdempotencyKeyTracker();

  const isDeposit = kind === 'deposit';
  const { data: allowed } = useQuery({
    queryKey: ['deposit-permission'],
    queryFn: () => transactionService.canDeposit(),
    enabled: isDeposit,
  });

  const submit = async (event) => {
    event.preventDefault();
    const decimal = toDecimalString(amount);
    if (decimal === undefined || !isPositiveDecimal(decimal)) {
      setError(t('validation.amountMin'));
      return;
    }
    const payload = { walletId: wallet.id, amount: decimal, description: description || undefined };
    try {
      setLoading(true);
      setError('');
      await transactionService[kind](payload, keys.current.keyFor(payload));
      keys.current.reset();
      setAmount('');
      setDescription('');
      // CurrencyInput keeps its own text, so the form is remounted below through this key.
      setVersion((v) => v + 1);
      toast.success(t(`movement.${kind}.success`));
      await Promise.all([queryClient.invalidateQueries({ queryKey: ['transactions'] }), refreshBalance()]);
    } catch (err) {
      setError(err.response?.data?.message || t('movement.failure'));
    } finally {
      setLoading(false);
    }
  };

  return (
    <Box sx={{ maxWidth: 600, mx: 'auto' }}>
      <Paper sx={{ p: 3 }}>
        <Typography variant="h5" gutterBottom>
          {t(`movement.${kind}.title`)}
        </Typography>
        <Typography variant="body2" color="textSecondary" sx={{ mb: 2 }}>
          {t('transfer.balance', { balance: formatCurrency(wallet?.balance || 0) })}
        </Typography>

        {isDeposit && allowed === false ? (
          <Alert severity="info">{t('movement.notAllowed')}</Alert>
        ) : (
          <form key={version} onSubmit={submit} noValidate>
            {error && (
              <Alert severity="error" sx={{ mb: 2 }}>
                {error}
              </Alert>
            )}
            <Typography component="label" htmlFor="amount" variant="body2" color="textSecondary">
              {t('transfer.amount')}
            </Typography>
            <CurrencyInput
              id="amount"
              className="currency-input"
              placeholder="R$ 0,00"
              prefix="R$ "
              decimalSeparator=","
              groupSeparator="."
              decimalsLimit={2}
              allowNegativeValue={false}
              onValueChange={(value) => setAmount(value ?? '')}
              style={{ width: '100%', padding: 12, fontSize: 24, border: '1px solid #ced4da', borderRadius: 4 }}
            />
            <TextField
              fullWidth
              label={t('transfer.description')}
              margin="normal"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              inputProps={{ maxLength: 500 }}
            />
            <Box sx={{ mt: 2, display: 'flex', gap: 2 }}>
              <Button variant="outlined" fullWidth component={Link} to="/wallet">
                {t('common.cancel')}
              </Button>
              <Button type="submit" variant="contained" fullWidth disabled={loading || !wallet}>
                {loading ? <CircularProgress size={24} /> : t(`movement.${kind}.submit`)}
              </Button>
            </Box>
          </form>
        )}
      </Paper>
    </Box>
  );
};

export default MoneyForm;
