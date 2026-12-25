// Same rule as the backend (RegisterRequest).
export const isStrongPassword = (value: string): boolean =>
  value.length >= 8 && /^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z])(?=.*[@#$%^&+=]).*$/.test(value);
