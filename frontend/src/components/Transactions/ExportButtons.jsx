import React, { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { toast } from 'react-toastify';
import { Box, Button } from '@mui/material';
import { transactionService } from '../../services/auth';
import { statementRows, toCsv } from '../../utils/statement';

const PAGE_SIZE = 100;
const MAX_PAGES = 50;

// The statement follows the filters on screen and is built in the browser.
const ExportButtons = ({ walletId, filters }) => {
  const { t } = useTranslation();
  const [busy, setBusy] = useState(false);

  const load = async () => {
    const items = [];
    for (let page = 0; page < MAX_PAGES; page += 1) {
      const data = await transactionService.getTransactions(walletId, page, PAGE_SIZE, filters);
      items.push(...data.content);
      if (items.length >= data.totalElements || data.content.length === 0) return items;
    }
    toast.warn(t('export.truncated', { count: items.length }));
    return items;
  };

  const run = async (format) => {
    setBusy(true);
    try {
      const labels = {
        headers: ['date', 'id', 'type', 'amount', 'status', 'description'].map((c) => t(`transactions.columns.${c}`)),
        type: (v) => t(`transactions.typeValue.${v}`),
        status: (v) => t(`transactions.statusValue.${v}`),
      };
      const rows = statementRows(await load(), walletId, labels);
      if (format === 'csv') {
        const url = URL.createObjectURL(new Blob([toCsv(labels.headers, rows)], { type: 'text/csv;charset=utf-8' }));
        const link = document.createElement('a');
        link.href = url;
        link.download = 'extrato-finpay.csv';
        link.click();
        URL.revokeObjectURL(url);
      } else {
        // Loaded only when asked for: the PDF library is large.
        const [{ jsPDF }, { default: autoTable }] = await Promise.all([import('jspdf'), import('jspdf-autotable')]);
        const pdf = new jsPDF({ orientation: 'landscape' });
        pdf.text(t('export.title'), 14, 12);
        autoTable(pdf, { head: [labels.headers], body: rows, startY: 18, styles: { fontSize: 8 } });
        pdf.save('extrato-finpay.pdf');
      }
    } catch {
      toast.error(t('export.failed'));
    } finally {
      setBusy(false);
    }
  };

  return (
    <Box display="flex" gap={1}>
      <Button size="small" variant="outlined" disabled={busy || !walletId} onClick={() => run('csv')}>
        {t('export.csv')}
      </Button>
      <Button size="small" variant="outlined" disabled={busy || !walletId} onClick={() => run('pdf')}>
        {t('export.pdf')}
      </Button>
    </Box>
  );
};

export default ExportButtons;
