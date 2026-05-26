ALTER TABLE transactions
    ADD COLUMN original_amount NUMERIC(18,4),
    ADD COLUMN original_currency TEXT,
    ADD COLUMN converted_amount NUMERIC(18,4),
    ADD COLUMN converted_currency TEXT,
    ADD COLUMN exchange_rate NUMERIC(18,8);

-- Backfill: existing rows are single-currency, so original == converted == amount.
UPDATE transactions
SET original_amount = amount,
    original_currency = currency,
    converted_amount = amount,
    converted_currency = currency,
    exchange_rate = 1
WHERE original_amount IS NULL;
