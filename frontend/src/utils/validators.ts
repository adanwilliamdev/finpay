export const isValidEmail = (email: string): boolean => {
  const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
  return emailRegex.test(email);
};

export const isValidPassword = (password: string): boolean => {
  // At least 8 characters, one uppercase, one lowercase, one number, one special character
  const passwordRegex = /^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=]).{8,}$/;
  return passwordRegex.test(password);
};

const allSameDigit = (value: string): boolean => /^(\d)\1+$/.test(value);

export const isValidCpf = (cpf: string): boolean => {
  if (!/^\d{11}$/.test(cpf) || allSameDigit(cpf)) return false;
  const checkDigit = (length: number): number => {
    let sum = 0;
    for (let i = 0; i < length; i += 1) sum += Number(cpf[i]) * (length + 1 - i);
    const remainder = (sum * 10) % 11;
    return remainder === 10 ? 0 : remainder;
  };
  return checkDigit(9) === Number(cpf[9]) && checkDigit(10) === Number(cpf[10]);
};

export const isValidCnpj = (cnpj: string): boolean => {
  if (!/^\d{14}$/.test(cnpj) || allSameDigit(cnpj)) return false;
  const weights = [6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2];
  const checkDigit = (length: number): number => {
    const w = weights.slice(weights.length - length);
    const sum = w.reduce((acc, weight, i) => acc + Number(cnpj[i]) * weight, 0);
    const remainder = sum % 11;
    return remainder < 2 ? 0 : 11 - remainder;
  };
  return checkDigit(12) === Number(cnpj[12]) && checkDigit(13) === Number(cnpj[13]);
};

// Optional field: empty is valid. Otherwise a CPF (11 digits) or CNPJ (14 digits) with valid check digits.
export const isValidDocument = (document?: string | null): boolean => {
  if (!document) return true;
  return isValidCpf(document) || isValidCnpj(document);
};

export const isValidAmount = (amount?: string | null): boolean => {
  if (!amount) return false;
  const numAmount = parseFloat(amount);
  return !isNaN(numAmount) && numAmount > 0;
};