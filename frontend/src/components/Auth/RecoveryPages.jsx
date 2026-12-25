import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Alert, Box, Button, Paper, TextField, Typography } from '@mui/material';
import { accountService } from '../../services/auth';
import { isStrongPassword } from '../../utils/password';

const Frame = ({ title, children }) => {
  const { t } = useTranslation();
  return (
    <Box sx={{ maxWidth: 440, mx: 'auto' }}>
      <Paper sx={{ p: 3 }}>
        <Typography variant="h5" gutterBottom>
          {title}
        </Typography>
        {children}
        <Typography variant="body2" sx={{ mt: 2 }}>
          <Link to="/login">{t('recovery.backToLogin')}</Link>
        </Typography>
      </Paper>
    </Box>
  );
};

// The token comes in the URL fragment, which is never sent to any server or proxy log.
const linkToken = () => window.location.hash.slice(1);

export const ForgotPassword = () => {
  const { t } = useTranslation();
  const [email, setEmail] = useState('');
  const [sent, setSent] = useState(false);
  const [error, setError] = useState('');

  const submit = async (event) => {
    event.preventDefault();
    try {
      setError('');
      await accountService.forgotPassword(email.trim());
      setSent(true);
    } catch (err) {
      setError(err.response?.data?.message || t('recovery.failure'));
    }
  };

  return (
    <Frame title={t('recovery.forgotTitle')}>
      {sent ? (
        <Alert severity="success">{t('recovery.sent')}</Alert>
      ) : (
        <form onSubmit={submit}>
          {error && <Alert severity="error">{error}</Alert>}
          <TextField fullWidth margin="normal" type="email" required label={t('login.email')} value={email}
            onChange={(e) => setEmail(e.target.value)} />
          <Button type="submit" variant="contained" fullWidth>
            {t('recovery.sendLink')}
          </Button>
        </form>
      )}
    </Frame>
  );
};

export const ResetPassword = () => {
  const { t } = useTranslation();
  const [password, setPassword] = useState('');
  const [done, setDone] = useState(false);
  const [error, setError] = useState('');

  const submit = async (event) => {
    event.preventDefault();
    if (!isStrongPassword(password)) {
      setError(t('validation.passwordStrength'));
      return;
    }
    try {
      setError('');
      await accountService.resetPassword(linkToken(), password);
      setDone(true);
    } catch (err) {
      setError(err.response?.data?.message || t('recovery.failure'));
    }
  };

  return (
    <Frame title={t('recovery.resetTitle')}>
      {done ? (
        <Alert severity="success">{t('recovery.resetDone')}</Alert>
      ) : (
        <form onSubmit={submit} noValidate>
          {error && <Alert severity="error">{error}</Alert>}
          <TextField fullWidth margin="normal" type="password" label={t('recovery.newPassword')} value={password}
            onChange={(e) => setPassword(e.target.value)} />
          <Button type="submit" variant="contained" fullWidth>
            {t('recovery.save')}
          </Button>
        </form>
      )}
    </Frame>
  );
};

export const VerifyEmail = () => {
  const { t } = useTranslation();
  const [state, setState] = useState('idle');

  // A button, not an effect: mail scanners that open links must not consume the token.
  const confirm = async () => {
    try {
      await accountService.verifyEmail(linkToken());
      setState('done');
    } catch {
      setState('failed');
    }
  };

  return (
    <Frame title={t('recovery.verifyTitle')}>
      {state === 'done' && <Alert severity="success">{t('recovery.verified')}</Alert>}
      {state === 'failed' && <Alert severity="error">{t('recovery.invalidLink')}</Alert>}
      {state === 'idle' && (
        <Button variant="contained" fullWidth onClick={confirm}>
          {t('recovery.confirmEmail')}
        </Button>
      )}
    </Frame>
  );
};
