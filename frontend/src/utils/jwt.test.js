import { decodeJwtPayload, isTokenExpired, msUntilExpiry } from './jwt';

// Builds an unsigned token the same way the backend encodes it: base64url, UTF-8 payload.
const makeToken = (payload) => {
  const utf8 = unescape(encodeURIComponent(JSON.stringify(payload)));
  const body = btoa(utf8).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  return `header.${body}.signature`;
};

describe('jwt utils', () => {
  it('decodes base64url payloads with accented characters', () => {
    const payload = { sub: 'user-1', fullName: 'João da Conceição', role: 'USER', exp: 1 };
    expect(decodeJwtPayload(makeToken(payload))).toEqual(payload);
  });

  it('rejects malformed tokens', () => {
    expect(() => decodeJwtPayload('not-a-jwt')).toThrow('Malformed token');
    expect(() => decodeJwtPayload(undefined)).toThrow('Malformed token');
  });

  it('detects expired and missing exp', () => {
    const now = 1_700_000_000_000;
    expect(isTokenExpired({ exp: now / 1000 - 1 }, now)).toBe(true);
    expect(isTokenExpired({ exp: now / 1000 + 60 }, now)).toBe(false);
    expect(isTokenExpired({}, now)).toBe(true);
  });

  it('computes the time left, never below zero', () => {
    const now = 1_700_000_000_000;
    expect(msUntilExpiry({ exp: now / 1000 + 60 }, now)).toBe(60_000);
    expect(msUntilExpiry({ exp: now / 1000 - 60 }, now)).toBe(0);
  });
});
