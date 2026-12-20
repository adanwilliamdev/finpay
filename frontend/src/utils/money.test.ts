import { isPositiveDecimal, toDecimalString } from './money';

describe('toDecimalString', () => {
  it('normalises pt-BR and plain inputs to a two-digit decimal string', () => {
    expect(toDecimalString('1.234,5')).toBe('1234.50');
    expect(toDecimalString('1234,56')).toBe('1234.56');
    expect(toDecimalString('10')).toBe('10.00');
    expect(toDecimalString('10.5')).toBe('10.50');
    expect(toDecimalString('R$ 0,01')).toBe('0.01');
    expect(toDecimalString('007,10')).toBe('7.10');
  });

  it('never goes through binary floating point', () => {
    // 0.1 + 0.2 style values and big amounts keep every digit.
    expect(toDecimalString('0,3')).toBe('0.30');
    expect(toDecimalString('123456789012345,67')).toBe('123456789012345.67');
  });

  it('rejects empty, malformed and over-precise values', () => {
    expect(toDecimalString('')).toBeUndefined();
    expect(toDecimalString(undefined)).toBeUndefined();
    expect(toDecimalString('abc')).toBeUndefined();
    expect(toDecimalString('-5')).toBeUndefined();
    expect(toDecimalString('1,234')).toBeUndefined();
    expect(toDecimalString('1.005')).toBeUndefined();
  });
});

describe('isPositiveDecimal', () => {
  it('is true only above zero', () => {
    expect(isPositiveDecimal('0.01')).toBe(true);
    expect(isPositiveDecimal('10.00')).toBe(true);
    expect(isPositiveDecimal('0.00')).toBe(false);
    expect(isPositiveDecimal(undefined)).toBe(false);
  });
});
