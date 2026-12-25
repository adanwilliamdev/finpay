import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useWallet } from '../../hooks/useWallet';
import { transactionService, walletService } from '../../services/auth';
import {
  Paper,
  Typography,
  Box,
  TextField,
  Button,
  Alert,
  CircularProgress,
  Stepper,
  Step,
  StepLabel,
  Card,
  CardContent,
} from '@mui/material';
import { useForm } from 'react-hook-form';
import { yupResolver } from '@hookform/resolvers/yup';
import * as yup from 'yup';
import CurrencyInput from 'react-currency-input-field';
import { toast } from 'react-toastify';
import { formatCurrency } from '../../utils/currencyFormatter';
import { createIdempotencyKeyTracker } from '../../utils/idempotency';
import { isPositiveDecimal, toDecimalString } from '../../utils/money';
import './currency-input.css';

// The amount stays a STRING from the input to the request body: it is normalised to a decimal
// string ("1250.50") and never converted to a binary float.
const createSchema = (t) =>
  yup
    .object({
      destinationWalletId: yup.string().required(t('validation.destinationRequired')),
      amount: yup
        .string()
        .required(t('validation.amountRequired'))
        .test('decimal', t('validation.amountDecimals'), (value) => !value || toDecimalString(value) !== undefined)
        .test('min', t('validation.amountMin'), (value) => {
          const decimal = toDecimalString(value);
          return decimal === undefined || isPositiveDecimal(decimal);
        }),
      description: yup.string().max(500, t('validation.descriptionMax')),
    })
    .required();

const TransferForm = () => {
  const { t } = useTranslation();
  const schema = useMemo(() => createSchema(t), [t]);
  const navigate = useNavigate();
  const { wallet, refreshBalance } = useWallet();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [transferredAmount, setTransferredAmount] = useState(null);
  const [activeStep, setActiveStep] = useState(0);
  const success = transferredAmount !== null;
  // Set once the recipient was looked up: the user still has to confirm before money moves.
  const [pending, setPending] = useState(null);
  const [limits, setLimits] = useState(null);
  useEffect(() => {
    // Informative only: the server enforces the limits, so a failure here is not an error.
    transactionService.getLimits().then(setLimits).catch(() => {});
  }, []);
  // One Idempotency-Key per logical transfer: pressing "Transfer" again after a timeout or an
  // error re-sends the SAME key, so the backend can never debit the wallet twice.
  const idempotencyKeys = useRef(null);
  if (idempotencyKeys.current === null) {
    idempotencyKeys.current = createIdempotencyKeyTracker();
  }

  const { register, handleSubmit, formState: { errors }, setValue } = useForm({
    resolver: yupResolver(schema),
    defaultValues: {
      destinationWalletId: '',
      amount: '',
      description: '',
    },
  });

  useEffect(() => {
    if (!success) return undefined;
    const timer = setTimeout(() => navigate('/'), 3000);
    return () => clearTimeout(timer);
  }, [success, navigate]);

  const review = async (data) => {
    if (!wallet) {
      toast.error(t('transfer.walletNotFound'));
      return;
    }
    const number = data.destinationWalletId.trim();
    if (number === wallet.walletNumber) {
      setError(t('transfer.sameWallet'));
      return;
    }

    try {
      setLoading(true);
      setError('');
      const recipient = await walletService.lookupRecipient(number);
      setPending({
        ownerName: recipient.ownerName,
        transfer: {
          sourceWalletId: wallet.id,
          destinationWalletId: number,
          amount: toDecimalString(data.amount),
          description: data.description || t('transfer.defaultDescription'),
        },
      });
      setActiveStep(1);
    } catch (err) {
      setError(err.response?.data?.message || t('transfer.lookupFailure'));
    } finally {
      setLoading(false);
    }
  };

  const confirm = async () => {
    const { transfer } = pending;
    try {
      setLoading(true);
      setError('');
      await transactionService.transfer(transfer, idempotencyKeys.current.keyFor(transfer));
      idempotencyKeys.current.reset();
      setTransferredAmount(transfer.amount);
      setActiveStep(2);
      await refreshBalance();
      toast.success(t('transfer.successToast'));
    } catch (err) {
      setError(err.response?.data?.message || t('transfer.failure'));
      toast.error(t('transfer.failureToast'));
    } finally {
      setLoading(false);
    }
  };

  const back = () => {
    setPending(null);
    setError('');
    setActiveStep(0);
  };

  const steps = [t('transfer.stepDetails'), t('transfer.stepConfirm')];

  return (
    <Box sx={{ maxWidth: 600, mx: 'auto' }}>
      <Paper sx={{ p: 3 }}>
        <Typography variant="h5" gutterBottom>
          {t('transfer.title')}
        </Typography>

        <Stepper activeStep={activeStep} sx={{ mb: 3 }}>
          {steps.map((label) => (
            <Step key={label}>
              <StepLabel>{label}</StepLabel>
            </Step>
          ))}
        </Stepper>

        {success ? (
          <Box textAlign="center" py={4}>
            <Typography variant="h6" color="success.main" gutterBottom>
              {t('transfer.success')}
            </Typography>
            <Typography variant="body1" color="textSecondary">
              {t('transfer.successDetail', { amount: formatCurrency(transferredAmount) })}
            </Typography>
            <Typography variant="body2" color="textSecondary" sx={{ mt: 2 }}>
              {t('transfer.redirecting')}
            </Typography>
          </Box>
        ) : (
          <>
            {error && (
              <Alert severity="error" sx={{ mb: 2 }}>
                {error}
              </Alert>
            )}

            {pending && (
              <Box>
                {[
                  ['transfer.recipient', pending.ownerName],
                  ['transfer.toWallet', pending.transfer.destinationWalletId],
                  ['transfer.amount', formatCurrency(pending.transfer.amount)],
                  ['transfer.description', pending.transfer.description],
                ].map(([label, value]) => (
                  <Box key={label} sx={{ mb: 2 }}>
                    <Typography variant="body2" color="textSecondary">{t(label)}</Typography>
                    <Typography variant="h6" sx={{ overflowWrap: 'anywhere' }}>{value}</Typography>
                  </Box>
                ))}
                <Box sx={{ mt: 3, display: 'flex', gap: 2 }}>
                  <Button variant="outlined" fullWidth onClick={back} disabled={loading}>
                    {t('transfer.back')}
                  </Button>
                  <Button variant="contained" fullWidth onClick={confirm} disabled={loading}>
                    {loading ? <CircularProgress size={24} /> : t('transfer.confirm')}
                  </Button>
                </Box>
              </Box>
            )}

            <form onSubmit={handleSubmit(review)} noValidate style={{ display: pending ? 'none' : undefined }}>
            <Card sx={{ mb: 3, bgcolor: 'grey.50' }}>
              <CardContent>
                <Typography variant="body2" color="textSecondary" gutterBottom>
                  {t('transfer.fromWallet')}
                </Typography>
                <Typography variant="body1" fontWeight="medium">
                  {wallet?.walletNumber || 'N/A'}
                </Typography>
                <Typography variant="body2" color="textSecondary">
                  {t('transfer.balance', { balance: formatCurrency(wallet?.balance || 0) })}
                </Typography>
                {limits && (
                  <Typography variant="body2" color="textSecondary">
                    {t(limits.night ? 'transfer.nightLimit' : 'transfer.dayLimit', {
                      each: formatCurrency(limits.perTransfer),
                      left: formatCurrency(Math.max(limits.total - limits.used, 0)),
                    })}
                  </Typography>
                )}
              </CardContent>
            </Card>

            <TextField
              fullWidth
              label={t('transfer.destination')}
              margin="normal"
              {...register('destinationWalletId')}
              error={!!errors.destinationWalletId}
              helperText={errors.destinationWalletId?.message}
              placeholder={t('transfer.destinationPlaceholder')}
            />

            <Box sx={{ mt: 2 }}>
              <Typography
                component="label"
                htmlFor="amount"
                variant="body2"
                color="textSecondary"
                gutterBottom
                sx={{ display: 'block' }}
              >
                {t('transfer.amount')}
              </Typography>
              <CurrencyInput
                id="amount"
                name="amount"
                className="currency-input"
                placeholder="R$ 0,00"
                prefix="R$ "
                decimalSeparator=","
                groupSeparator="."
                decimalsLimit={2}
                allowNegativeValue={false}
                onValueChange={(value) => setValue('amount', value ?? '')}
                style={{
                  width: '100%',
                  padding: '12px',
                  fontSize: '24px',
                  border: '1px solid #ced4da',
                  borderRadius: '4px',
                }}
              />
              {errors.amount && (
                <Typography variant="caption" color="error" role="alert">
                  {errors.amount.message}
                </Typography>
              )}
            </Box>

            <TextField
              fullWidth
              label={t('transfer.description')}
              margin="normal"
              multiline
              rows={2}
              {...register('description')}
              error={!!errors.description}
              helperText={errors.description?.message}
              placeholder={t('transfer.descriptionPlaceholder')}
            />

            <Box sx={{ mt: 3, display: 'flex', gap: 2 }}>
              <Button variant="outlined" fullWidth onClick={() => navigate('/')}>
                {t('common.cancel')}
              </Button>
              <Button type="submit" variant="contained" fullWidth disabled={loading}>
                {loading ? <CircularProgress size={24} /> : t('transfer.submit')}
              </Button>
            </Box>
            </form>
          </>
        )}
      </Paper>
    </Box>
  );
};

export default TransferForm;
