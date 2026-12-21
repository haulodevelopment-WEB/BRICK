ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS description VARCHAR(1000);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_organizations_account_type'
    ) THEN
        ALTER TABLE organizations
            ADD CONSTRAINT chk_organizations_account_type
            CHECK (account_type IN ('PERSONAL', 'ORGANIZATION'));
    END IF;
END $$;

ALTER TABLE organization_addresses
    ALTER COLUMN country DROP NOT NULL,
    ALTER COLUMN registered_address DROP NOT NULL,
    ALTER COLUMN city DROP NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_users_email_lower ON users (lower(email));
