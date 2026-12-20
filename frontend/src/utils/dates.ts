const LOCALE = 'pt-BR';

const toDate = (value: string | number | Date) => (value instanceof Date ? value : new Date(value));

export const formatDate = (value: string | number | Date): string =>
  toDate(value).toLocaleDateString(LOCALE);

export const formatDateTime = (value: string | number | Date): string =>
  toDate(value).toLocaleString(LOCALE);
