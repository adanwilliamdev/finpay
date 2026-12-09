// JWTs are base64url encoded (RFC 7515): "-" and "_" instead of "+" and "/", no padding, and the
// payload is UTF-8. Plain atob() breaks on all three (e.g. a fullName with accents).
export const decodeJwtPayload = (token) => {
  const part = typeof token === 'string' ? token.split('.')[1] : undefined;
  if (!part) {
    throw new Error('Malformed token');
  }
  const base64 = part.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(part.length / 4) * 4, '=');
  const binary = atob(base64);
  const json = decodeURIComponent(
    Array.from(binary, (char) => `%${char.charCodeAt(0).toString(16).padStart(2, '0')}`).join('')
  );
  return JSON.parse(json);
};

// A token without a numeric "exp" is treated as expired: the backend always sets one.
export const isTokenExpired = (payload, nowMs = Date.now()) =>
  typeof payload?.exp !== 'number' || payload.exp * 1000 <= nowMs;

// Milliseconds until the token expires (never negative).
export const msUntilExpiry = (payload, nowMs = Date.now()) =>
  typeof payload?.exp === 'number' ? Math.max(0, payload.exp * 1000 - nowMs) : 0;
