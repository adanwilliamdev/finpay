const DECIMAL_STRING = /^\d+(\.\d{1,2})?$/;

/**
 * Turns what the user typed/what the input component hands over ("1.234,5", "1234,50", "10.5")
 * into the canonical decimal string sent to the API: digits, a dot, exactly two fraction digits.
 * Returns undefined when the text is not a valid non-negative amount with at most two decimals.
 * Nothing here goes through Number/parseFloat, so there is no floating-point rounding.
 */
export const toDecimalString = (raw: string | null | undefined): string | undefined => {
  if (raw === undefined || raw === null) return undefined;
  const text = String(raw).trim().replace(/^R\$\s*/, '');
  if (!text) return undefined;

  // "1.234,56" (pt-BR grouping) -> "1234.56"; a lone "." is already a decimal point.
  const normalised = text.includes(',') ? text.replace(/\./g, '').replace(',', '.') : text;
  if (!DECIMAL_STRING.test(normalised)) return undefined;

  const [integer, fraction = ''] = normalised.split('.');
  return `${integer.replace(/^0+(?=\d)/, '')}.${fraction.padEnd(2, '0')}`;
};

/** True when the decimal string is strictly greater than zero (string compare, no floats). */
export const isPositiveDecimal = (value: string | undefined): boolean =>
  !!value && /[1-9]/.test(value);
