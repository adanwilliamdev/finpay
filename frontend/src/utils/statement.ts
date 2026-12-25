import type { Transaction } from '../types';
import { getDirection } from './transactions';

export interface StatementLabels {
  headers: string[];
  type: (value: string) => string;
  status: (value: string) => string;
}

export const statementRows = (items: Transaction[], walletId: string, labels: StatementLabels): string[][] =>
  items.map((tx) => [
    new Date(tx.createdAt).toLocaleString('pt-BR'),
    tx.transactionId,
    labels.type(tx.type),
    (getDirection(tx, walletId) === 'out' ? '-' : '') + Number(tx.amount).toFixed(2).replace('.', ','),
    labels.status(tx.status),
    tx.description ?? '',
  ]);

// Spreadsheets run cells that start with these as formulas, and descriptions are typed by other
// people: prefix them with an apostrophe. The amount column (index 3) is ours, so it stays numeric.
const cell = (value: string, column: number): string => {
  const safe = column !== 3 && /^[=+\-@\t\r]/.test(value) ? `'${value}` : value;
  return `"${safe.replace(/"/g, '""')}"`;
};

/** Semicolon-separated with a BOM, which is what Excel in pt-BR opens correctly. */
export const toCsv = (headers: string[], rows: string[][]): string =>
  '\uFEFF' + [headers, ...rows].map((row) => row.map(cell).join(';')).join('\r\n');
