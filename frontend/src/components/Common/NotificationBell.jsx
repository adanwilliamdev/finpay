import React, { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Link } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Badge, IconButton, Menu, MenuItem, Typography } from '@mui/material';
import { NotificationsNoneOutlined } from '@mui/icons-material';
import { notificationService } from '../../services/auth';
import { useAuth } from '../../hooks/useAuth';
import { formatCurrency } from '../../utils/currencyFormatter';
import { formatDateTime } from '../../utils/dates';

const POLL_MS = 30000;

const NotificationBell = () => {
  const { t } = useTranslation();
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [anchor, setAnchor] = useState(null);
  const key = ['notifications', user?.userId];
  const { data } = useQuery({ queryKey: key, queryFn: () => notificationService.inbox(), refetchInterval: POLL_MS });
  const unread = data?.unread ?? 0;

  const close = async () => {
    setAnchor(null);
    if (unread > 0) {
      await notificationService.markAllRead();
      // New money may have arrived: refresh what is on screen too.
      await queryClient.invalidateQueries();
    }
  };

  return (
    <>
      <IconButton aria-label={t('nav.notifications')} onClick={(e) => setAnchor(e.currentTarget)}>
        <Badge badgeContent={unread} color="secondary">
          <NotificationsNoneOutlined fontSize="small" />
        </Badge>
      </IconButton>
      <Menu anchorEl={anchor} open={Boolean(anchor)} onClose={close} PaperProps={{ sx: { maxWidth: 360 } }}>
        {!data?.items?.length && <MenuItem disabled>{t('notifications.empty')}</MenuItem>}
        {data?.items?.map((n) => (
          <MenuItem
            key={n.id}
            component={Link}
            to="/transactions"
            onClick={close}
            sx={{ display: 'block', whiteSpace: 'normal' }}
          >
            <Typography variant="body2" fontWeight={n.readAt ? 400 : 700}>
              {t(`notifications.${n.type}`, { name: n.actorName, amount: formatCurrency(n.amount) })}
            </Typography>
            <Typography variant="caption" color="textSecondary">
              {formatDateTime(n.createdAt)}
            </Typography>
          </MenuItem>
        ))}
      </Menu>
    </>
  );
};

export default NotificationBell;
