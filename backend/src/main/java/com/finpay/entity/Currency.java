package com.finpay.entity;

/**
 * Currencies a wallet can hold. Persisted by name (ISO 4217 code) in a VARCHAR(3) column that is
 * also protected by a CHECK constraint (migration V15), so an unsupported code cannot be stored
 * even by a client that bypasses the application.
 * <p>
 * Adding a currency means adding a constant here AND a migration that widens the CHECK constraint.
 */
public enum Currency {
    BRL
}
