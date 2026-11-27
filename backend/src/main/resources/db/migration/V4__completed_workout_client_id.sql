-- Offline sync idempotency: the mobile client generates a workout UUID once and
-- retries the same payload until the backend confirms it. The pair must be
-- unique per user so a lost response cannot create a duplicate workout.
ALTER TABLE completed_workouts
    ADD COLUMN client_workout_id UUID;

ALTER TABLE completed_workouts
    ADD CONSTRAINT uq_completed_workouts_client
        UNIQUE (user_id, client_workout_id);

-- Feedback is upserted by the mobile offline sync; track the latest edit.
ALTER TABLE workout_feedback
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
