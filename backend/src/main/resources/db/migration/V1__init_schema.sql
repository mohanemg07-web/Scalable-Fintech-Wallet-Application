CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email TEXT UNIQUE NOT NULL,
    name TEXT NOT NULL,
    oauth_provider TEXT,
    oauth_id TEXT,
    password_hash TEXT,
    role TEXT NOT NULL DEFAULT 'USER',
    created_at TIMESTAMPTZ DEFAULT now()
);

CREATE TABLE accounts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID REFERENCES users(id),
    currency TEXT DEFAULT 'USD',
    balance NUMERIC(18,4) NOT NULL DEFAULT 0 CHECK (balance >= 0),
    version BIGINT DEFAULT 0,
    updated_at TIMESTAMPTZ DEFAULT now()
);

CREATE INDEX idx_accounts_user ON accounts(user_id);

CREATE TABLE transactions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    sender_id UUID REFERENCES accounts(id),
    receiver_id UUID REFERENCES accounts(id),
    amount NUMERIC(18,4) NOT NULL CHECK (amount > 0),
    currency TEXT DEFAULT 'USD',
    description TEXT,
    status TEXT DEFAULT 'PENDING' CHECK (status IN ('PENDING','COMPLETED','FAILED','FLAGGED')),
    fraud_score FLOAT,
    fraud_reason TEXT,
    reviewed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ DEFAULT now()
);

CREATE INDEX idx_transactions_sender ON transactions(sender_id);
CREATE INDEX idx_transactions_receiver ON transactions(receiver_id);
CREATE INDEX idx_transactions_created ON transactions(created_at);
CREATE INDEX idx_transactions_status ON transactions(status);

CREATE TABLE ledger_entries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id UUID NOT NULL,
    account_id UUID REFERENCES accounts(id),
    direction TEXT CHECK (direction IN ('DEBIT','CREDIT')),
    amount NUMERIC(18,4) NOT NULL CHECK (amount > 0),
    balance_after NUMERIC(18,4) NOT NULL,
    created_at TIMESTAMPTZ DEFAULT now()
);

CREATE INDEX idx_ledger_transaction ON ledger_entries(transaction_id);
CREATE INDEX idx_ledger_account ON ledger_entries(account_id);
