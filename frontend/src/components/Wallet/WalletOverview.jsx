import React from 'react';
import { useTranslation } from 'react-i18next';
import { useQuery } from '@tanstack/react-query';
import WalletKeys from './WalletKeys';
import { useWallet } from '../../hooks/useWallet';
import { transactionService } from '../../services/auth';
import {
  Grid,
  Paper,
  Typography,
  Box,
  Chip,
  Divider,
  CircularProgress,
  Button,
} from '@mui/material';
import {
  AccountBalanceWallet,
  History,
} from '@mui/icons-material';
import { formatCurrency } from '../../utils/currencyFormatter';
import { formatDate } from '../../utils/dates';
import { Link } from 'react-router-dom';

const WalletOverview = () => {
  const { t } = useTranslation();
  const { wallet, balance, loading } = useWallet();
  const { data: canDeposit } = useQuery({
    queryKey: ['deposit-permission'],
    queryFn: () => transactionService.canDeposit(),
  });

  if (loading) {
    return (
      <Box display="flex" justifyContent="center" alignItems="center" minHeight="60vh">
        <CircularProgress />
      </Box>
    );
  }

  if (!wallet) {
    return (
      <Typography variant="h6" align="center">
        {t('wallet.notFound')}
      </Typography>
    );
  }

  return (
    <Box>
      <Typography variant="h4" gutterBottom>
        {t('wallet.title')}
      </Typography>

      <Grid container spacing={3}>
        <Grid item xs={12} md={6}>
          <Paper sx={{ p: 3 }}>
            <Box display="flex" alignItems="center" mb={2}>
              <AccountBalanceWallet sx={{ fontSize: 40, color: 'primary.main', mr: 2 }} />
              <Box>
                <Typography variant="h6">{t('wallet.balance')}</Typography>
                <Typography variant="h4" fontWeight="bold">
                  {formatCurrency(wallet.balance)}
                </Typography>
              </Box>
            </Box>

            <Divider sx={{ my: 2 }} />

            <Grid container spacing={2}>
              <Grid item xs={6}>
                <Typography variant="body2" color="textSecondary">
                  {t('wallet.number')}
                </Typography>
                <Typography variant="body1" fontWeight="medium">
                  {wallet.walletNumber}
                </Typography>
              </Grid>
              <Grid item xs={6}>
                <Typography variant="body2" color="textSecondary">
                  {t('wallet.status')}
                </Typography>
                <Chip
                  label={t(`wallet.statusValue.${wallet.status}`, { defaultValue: wallet.status })}
                  color={wallet.status === 'ACTIVE' ? 'success' : 'error'}
                  size="small"
                />
              </Grid>
              <Grid item xs={6}>
                <Typography variant="body2" color="textSecondary">
                  {t('wallet.currency')}
                </Typography>
                <Typography variant="body1">{wallet.currency}</Typography>
              </Grid>
              <Grid item xs={6}>
                <Typography variant="body2" color="textSecondary">
                  {t('wallet.created')}
                </Typography>
                <Typography variant="body1">
                  {formatDate(wallet.createdAt)}
                </Typography>
              </Grid>
            </Grid>
          </Paper>
        </Grid>

        <Grid item xs={12} md={6}>
          <Grid container spacing={3}>
            <Grid item xs={12}>
              <Paper sx={{ p: 3 }}>
                <Typography variant="h6" gutterBottom>
                  {t('wallet.quickActions')}
                </Typography>
                <Box display="flex" gap={2} flexWrap="wrap">
                  <Button
                    variant="contained"
                    component={Link}
                    to="/transfer"
                    startIcon={<AccountBalanceWallet />}
                  >
                    {t('wallet.transfer')}
                  </Button>
                  {canDeposit && (
                    <Button variant="outlined" component={Link} to="/deposit">
                      {t('wallet.deposit')}
                    </Button>
                  )}
                  <Button variant="outlined" component={Link} to="/withdraw">
                    {t('wallet.withdraw')}
                  </Button>
                  <Button
                    variant="outlined"
                    startIcon={<History />}
                    component={Link}
                    to="/transactions"
                  >
                    {t('wallet.history')}
                  </Button>
                </Box>
              </Paper>
            </Grid>

            <Grid item xs={12}>
              <Paper sx={{ p: 3 }}>
                <Typography variant="h6" gutterBottom>
                  {t('wallet.summary')}
                </Typography>
                <Grid container spacing={2}>
                  <Grid item xs={6}>
                    <Typography variant="body2" color="textSecondary">
                      {t('wallet.totalDeposits')}
                    </Typography>
                    <Typography variant="body1" fontWeight="medium" color="success.main">
                      {formatCurrency(balance ? balance.totalDeposits : 0)}
                    </Typography>
                  </Grid>
                  <Grid item xs={6}>
                    <Typography variant="body2" color="textSecondary">
                      {t('wallet.totalWithdrawals')}
                    </Typography>
                    <Typography variant="body1" fontWeight="medium" color="error.main">
                      {formatCurrency(balance ? balance.totalWithdrawals : 0)}
                    </Typography>
                  </Grid>
                  {[
                    ['wallet.totalTransfersIn', balance?.totalTransfersIn, 'success.main'],
                    ['wallet.totalTransfersOut', balance?.totalTransfersOut, 'error.main'],
                  ].map(([label, value, color]) => (
                    <Grid item xs={6} key={label}>
                      <Typography variant="body2" color="textSecondary">{t(label)}</Typography>
                      <Typography variant="body1" fontWeight="medium" color={color}>
                        {formatCurrency(value || 0)}
                      </Typography>
                    </Grid>
                  ))}
                  <Grid item xs={12}>
                    <Typography variant="body2" color="textSecondary">
                      {t('wallet.totalTransactions')}
                    </Typography>
                    <Typography variant="body1" fontWeight="medium">
                      {balance ? balance.totalTransactions : 0}
                    </Typography>
                  </Grid>
                </Grid>
              </Paper>
            </Grid>
          </Grid>
        </Grid>
      </Grid>
      <WalletKeys />
    </Box>
  );
};

export default WalletOverview;