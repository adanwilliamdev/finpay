import React from 'react';
import { useTranslation } from 'react-i18next';
import { useQuery } from '@tanstack/react-query';
import { toast } from 'react-toastify';
import { Box, Button, Paper, Typography } from '@mui/material';
import { keyService } from '../../services/auth';
import { useAuth } from '../../hooks/useAuth';

const WalletKeys = () => {
  const { t } = useTranslation();
  const { user } = useAuth();
  const { data = [], refetch } = useQuery({
    queryKey: ['wallet-keys', user?.userId],
    queryFn: () => keyService.list(),
  });

  const run = async (action) => {
    try {
      await action();
      await refetch();
    } catch (err) {
      toast.error(err.response?.data?.message || t('keys.failure'));
    }
  };

  return (
    <Paper sx={{ p: 3, mt: 3 }}>
      <Typography variant="h6" gutterBottom>
        {t('keys.title')}
      </Typography>
      {data.map((key) => (
        <Box key={key.id} display="flex" alignItems="center" gap={2} mb={1} flexWrap="wrap">
          <Typography sx={{ flex: 1, overflowWrap: 'anywhere' }}>
            {t(`keys.type.${key.type}`)}: {key.value}
          </Typography>
          <Button size="small" onClick={() => run(() => navigator.clipboard.writeText(key.value))}>
            {t('keys.copy')}
          </Button>
          <Button size="small" color="error" onClick={() => run(() => keyService.remove(key.id))}>
            {t('keys.remove')}
          </Button>
        </Box>
      ))}
      <Box display="flex" gap={1} mt={2} flexWrap="wrap">
        {['EMAIL', 'DOCUMENT', 'RANDOM'].map((type) => (
          <Button key={type} variant="outlined" size="small" onClick={() => run(() => keyService.create(type))}>
            {t(`keys.add.${type}`)}
          </Button>
        ))}
      </Box>
    </Paper>
  );
};

export default WalletKeys;
