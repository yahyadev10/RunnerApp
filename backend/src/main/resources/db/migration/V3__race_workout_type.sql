-- Phase 3: race day is a first-class workout prescription.
ALTER TABLE planned_workouts DROP CONSTRAINT ck_planned_workouts_type;

ALTER TABLE planned_workouts ADD CONSTRAINT ck_planned_workouts_type CHECK (
    workout_type IN (
        'EASY_RUN', 'RECOVERY_RUN', 'LONG_RUN', 'TEMPO_RUN', 'INTERVAL_TRAINING',
        'FARTLEK', 'THRESHOLD_TRAINING', 'REST_DAY', 'CROSS_TRAINING', 'RACE'
    )
);
