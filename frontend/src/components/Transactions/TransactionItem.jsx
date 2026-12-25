import React from 'react';
import { useTranslation } from 'react-i18next';
import { TableRow, TableCell, Typography, Box, Chip, Button } from '@mui/material';
import { ArrowUpward, ArrowDownward, SwapHoriz } from '@mui/icons-material';
import { formatCurrency } from '../../utils/currencyFormatter';
import { formatDateTime } from '../../utils/dates';
import { getDirection, signedPrefix, reversalActions } from '../../utils/transactions';

const STATUS_COLORS = {
  COMPLETED: 'success',
  PENDING: 'warning',
  FAILED: 'error',
  REVERSED: 'info',
};

const DIRECTION_STYLE = {
  in: { color: 'success.main', Icon: ArrowDownward },
  out: { color: 'error.main', Icon: ArrowUpward },
  neutral: { color: 'text.primary', Icon: SwapHoriz },
};

// One row of the history table. `direction` is relative to the signed-in user's wallet, so a
// received transfer shows "+" in green and a sent one "-" in red.
const TransactionItem = ({ transaction, walletId, role, onAction, busy = false }) => {
  const { t } = useTranslation();
  const direction = getDirection(transaction, walletId);
  const { color, Icon } = DIRECTION_STYLE[direction];
  const failed = transaction.status === 'FAILED';

  return (
    <TableRow hover>
      <TableCell>
        <Typography variant="caption" sx={{ fontWeight: 'medium' }}>
          {transaction.transactionId}
        </Typography>
      </TableCell>
      <TableCell>
        <Box display="flex" alignItems="center" gap={1}>
          <Icon fontSize="small" sx={{ color }} />
          <Typography variant="body2">
            {t(`transactions.typeValue.${transaction.type}`, { defaultValue: transaction.type })}
          </Typography>
        </Box>
      </TableCell>
      <TableCell>
        <Typography
          variant="body2"
          sx={{ color: failed ? 'text.disabled' : color, fontWeight: 'medium' }}
        >
          {failed ? '' : signedPrefix(direction)}
          {formatCurrency(transaction.amount)}
        </Typography>
      </TableCell>
      <TableCell>
        <Chip
          label={t(`transactions.statusValue.${transaction.status}`, { defaultValue: transaction.status })}
          color={STATUS_COLORS[transaction.status] || 'default'}
          size="small"
        />
        {transaction.status === 'COMPLETED' && ['PENDING', 'REJECTED'].includes(transaction.reversalRequestStatus) && (
          <Typography variant="caption" display="block" color="textSecondary">
            {t(`transactions.requestValue.${transaction.reversalRequestStatus}`)}
          </Typography>
        )}
      </TableCell>
      <TableCell>
        <Typography variant="body2" noWrap sx={{ maxWidth: 200 }}>
          {transaction.description || t('common.noDescription')}
        </Typography>
      </TableCell>
      <TableCell>
        <Typography variant="body2">{formatDateTime(transaction.createdAt)}</Typography>
      </TableCell>
      <TableCell align="right">
        {onAction &&
          reversalActions(transaction, walletId, role).map((action) => (
            <Button
              key={action}
              size="small"
              color={action === 'approve' ? 'success' : 'warning'}
              disabled={busy}
              onClick={() => onAction(transaction, action)}
            >
              {t(`transactions.action.${action}`)}
            </Button>
          ))}
      </TableCell>
    </TableRow>
  );
};

export default TransactionItem;
