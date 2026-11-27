-- ===========================================================================
-- PacePilot AI - Phase 2 runner onboarding
-- ===========================================================================

ALTER TABLE runner_profiles
    ADD COLUMN onboarding_completed_at TIMESTAMPTZ;

ALTER TABLE personal_records
    ALTER COLUMN achieved_on DROP NOT NULL;

CREATE INDEX idx_runner_profiles_completed
    ON runner_profiles (onboarding_completed_at);
