-- One row per customer who saved a profile (ADR 0010, BR-USR-15). Signing up or reading never creates one; deleting the
-- profile deletes the row (BR-USR-18). Customer-owned data: no merchant_id (system rule 4).
CREATE TABLE customers
(
    -- CustomerId = the `sub` of the customer's token.
    customer_id UUID PRIMARY KEY,
    -- Stored exactly as sent. VARCHAR counts code points, as the domain's limit does.
    name        VARCHAR(255) NOT NULL,
    -- E.164.
    phone       VARCHAR(16)  NOT NULL,
    -- New on every write, never reused; the API's opaque `revision`.
    revision    UUID         NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    CONSTRAINT ck_customers_name CHECK (name <> ''),
    CONSTRAINT ck_customers_phone CHECK (phone ~ '^\+[1-9][0-9]{7,14}$')
);
