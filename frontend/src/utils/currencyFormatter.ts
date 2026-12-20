const formatter = new Intl.NumberFormat('pt-BR', {
  style: 'currency',
  currency: 'BRL',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

// Display only: amounts that are SENT to the API never go through this (see utils/money.ts).
export const formatCurrency = (value: number | string | null | undefined): string => {
  if (value === undefined || value === null) {
    return formatter.format(0);
  }

  const numValue = typeof value === 'string' ? parseFloat(value) : value;

  if (isNaN(numValue)) {
    return formatter.format(0);
  }

  return formatter.format(numValue);
};

export const parseCurrency = (value: string | null | undefined): number => {
  if (!value) return 0;
  const cleanValue = value.replace('R$', '').replace(/\./g, '').replace(',', '.').trim();
  return parseFloat(cleanValue) || 0;
};
