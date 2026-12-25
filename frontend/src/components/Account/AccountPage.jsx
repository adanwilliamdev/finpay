import React, { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { toast } from 'react-toastify';
import { Alert, Box, Button, Paper, TextField, Typography } from '@mui/material';
import { useAuth } from '../../hooks/useAuth';
import { accountService } from '../../services/auth';
import { isStrongPassword } from '../../utils/password';

const AccountPage = () => {
  const { t } = useTranslation();
  const { user } = useAuth();
  const [current, setCurrent] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');

  const resend = async () => {
    try {
      await accountService.resendVerification();
      toast.success(t('account.resent'));
    } catch (err) {
      toast.error(err.response?.data?.message || t('recovery.failure'));
    }
  };

  const submit = async (event) => {
    event.preventDefault();
    if (!isStrongPassword(password)) {
      setError(t('validation.passwordStrength'));
      return;
    }
    try {
      setError('');
      await accountService.changePassword(current, password);
      setCurrent('');
      setPassword('');
      toast.success(t('account.changed'));
    } catch (err) {
      setError(err.response?.data?.message || t('recovery.failure'));
    }
  };

  return (
    <Box sx={{ maxWidth: 600, mx: 'auto' }}>
      {user?.emailVerified === false && (
        <Alert severity="warning" sx={{ mb: 2 }} action={<Button onClick={resend}>{t('account.resend')}</Button>}>
          {t('account.unverified')}
        </Alert>
      )}
      <Paper sx={{ p: 3 }}>
        <Typography variant="h5" gutterBottom>
          {t('account.changePassword')}
        </Typography>
        <form onSubmit={submit} noValidate>
          {error && <Alert severity="error">{error}</Alert>}
          <TextField fullWidth margin="normal" type="password" label={t('account.currentPassword')} value={current}
            onChange={(e) => setCurrent(e.target.value)} />
          <TextField fullWidth margin="normal" type="password" label={t('recovery.newPassword')} value={password}
            onChange={(e) => setPassword(e.target.value)} />
          <Button type="submit" variant="contained" disabled={!current || !password}>
            {t('recovery.save')}
          </Button>
        </form>
      </Paper>
    </Box>
  );
};

export default AccountPage;
