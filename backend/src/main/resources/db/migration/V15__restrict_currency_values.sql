-- currency was a free VARCHAR(3): any three characters were accepted. Restrict it to the
-- currencies the application supports (see com.finpay.entity.Currency). To support a new
-- currency, add it to the enum and widen these constraints in a new migration.
ALTER TABLE wallets ADD CONSTRAINT chk_wallets_currency
    CHECK (currency IN ('BRL'));

ALTER TABLE transactions ADD CONSTRAINT chk_transactions_currency
    CHECK (currency IN ('BRL'));
