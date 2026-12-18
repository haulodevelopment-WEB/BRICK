-- Support direct employee creation with forced first-login password change and profile onboarding.
ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS must_change_password boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS onboarding_profile_required boolean NOT NULL DEFAULT false;
