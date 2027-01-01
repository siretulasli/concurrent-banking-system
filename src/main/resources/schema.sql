CREATE TABLE IF NOT EXISTS accounts (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_number varchar(36) NOT NULL UNIQUE,
    balance numeric(19,2) NOT NULL DEFAULT 0 CHECK (balance >= 0),
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL
);
CREATE TABLE IF NOT EXISTS financial_transactions (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_key varchar(100) NOT NULL UNIQUE,
    type varchar(16) NOT NULL,
    source_id bigint REFERENCES accounts(id) DEFERRABLE INITIALLY DEFERRED,
    destination_id bigint REFERENCES accounts(id) DEFERRABLE INITIALLY DEFERRED,
    amount numeric(19,2) NOT NULL CHECK (amount > 0),
    created_at timestamptz NOT NULL,
    CHECK ((type='DEPOSIT' AND source_id IS NULL AND destination_id IS NOT NULL)
        OR (type='WITHDRAWAL' AND source_id IS NOT NULL AND destination_id IS NULL)
        OR (type='TRANSFER' AND source_id IS NOT NULL AND destination_id IS NOT NULL AND source_id <> destination_id))
);
CREATE INDEX IF NOT EXISTS movements_src ON financial_transactions(source_id,id DESC);
CREATE INDEX IF NOT EXISTS movements_dst ON financial_transactions(destination_id,id DESC);
