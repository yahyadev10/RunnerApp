-- ===========================================================================
-- PacePilot AI - initial relational schema
-- PostgreSQL 16
--
-- Phase 1 actively uses users + refresh_tokens. The remaining tables define
-- the complete initial model so later phases add behavior, not schema churn.
-- ===========================================================================

-- ---------------------------------------------------------------------------
-- Identity
-- ---------------------------------------------------------------------------
CREATE TABLE users (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    full_name     VARCHAR(120) NOT NULL,
    role          VARCHAR(32)  NOT NULL DEFAULT 'USER',
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN'))
);

CREATE TABLE refresh_tokens (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL,
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked     BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);

-- ---------------------------------------------------------------------------
-- Runner profile, objectives, availability
-- ---------------------------------------------------------------------------
CREATE TABLE runner_profiles (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id               UUID         NOT NULL,
    age                   INTEGER,
    weight_kg             NUMERIC(5, 2),
    height_cm             NUMERIC(5, 2),
    preferred_language    VARCHAR(8)   NOT NULL DEFAULT 'en',
    time_zone             VARCHAR(64)  NOT NULL DEFAULT 'UTC',
    experience_level      VARCHAR(32),
    experience_months     INTEGER,
    weekly_frequency      INTEGER,
    avg_weekly_distance_km NUMERIC(6, 2),
    comfortable_distance_km NUMERIC(6, 2),
    fatigue_level         INTEGER,
    recovery_status       VARCHAR(16),
    injuries              TEXT,
    current_pain          TEXT,
    sleep_hours           NUMERIC(4, 1),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_runner_profiles_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_runner_profiles_user UNIQUE (user_id),
    CONSTRAINT ck_runner_profiles_age CHECK (age IS NULL OR age BETWEEN 13 AND 100),
    CONSTRAINT ck_runner_profiles_experience CHECK (
        experience_level IS NULL OR experience_level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')
    ),
    CONSTRAINT ck_runner_profiles_frequency CHECK (
        weekly_frequency IS NULL OR weekly_frequency BETWEEN 0 AND 14
    ),
    CONSTRAINT ck_runner_profiles_fatigue CHECK (
        fatigue_level IS NULL OR fatigue_level BETWEEN 1 AND 10
    ),
    CONSTRAINT ck_runner_profiles_recovery CHECK (
        recovery_status IS NULL OR recovery_status IN ('POOR', 'FAIR', 'GOOD')
    ),
    CONSTRAINT ck_runner_profiles_sleep CHECK (
        sleep_hours IS NULL OR sleep_hours BETWEEN 0 AND 24
    ),
    CONSTRAINT ck_runner_profiles_weight CHECK (weight_kg IS NULL OR weight_kg > 0),
    CONSTRAINT ck_runner_profiles_height CHECK (height_cm IS NULL OR height_cm > 0)
);

CREATE TABLE running_objectives (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    runner_profile_id  UUID        NOT NULL,
    objective_type     VARCHAR(32) NOT NULL,
    target_race_date   DATE,
    target_time_seconds INTEGER,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_running_objectives_profile FOREIGN KEY (runner_profile_id)
        REFERENCES runner_profiles (id) ON DELETE CASCADE,
    CONSTRAINT uq_running_objectives_type UNIQUE (runner_profile_id, objective_type),
    CONSTRAINT ck_running_objectives_type CHECK (objective_type IN (
        'RUN_FASTER', 'IMPROVE_ENDURANCE', 'INCREASE_DISTANCE', 'IMPROVE_PACE',
        'BREAK_RECORD', 'START_RUNNING', 'RETURN_TO_RUNNING', 'RACE_5K',
        'RACE_10K', 'RACE_HALF_MARATHON', 'RACE_MARATHON'
    )),
    CONSTRAINT ck_running_objectives_time CHECK (
        target_time_seconds IS NULL OR target_time_seconds > 0
    )
);

CREATE INDEX idx_running_objectives_profile ON running_objectives (runner_profile_id);

CREATE TABLE training_availability (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    runner_profile_id     UUID        NOT NULL,
    training_days_per_week INTEGER    NOT NULL,
    preferred_training_days JSONB     NOT NULL DEFAULT '[]'::jsonb,
    rest_days             JSONB       NOT NULL DEFAULT '[]'::jsonb,
    max_session_minutes   INTEGER,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_training_availability_profile FOREIGN KEY (runner_profile_id)
        REFERENCES runner_profiles (id) ON DELETE CASCADE,
    CONSTRAINT uq_training_availability_profile UNIQUE (runner_profile_id),
    CONSTRAINT ck_training_availability_days CHECK (training_days_per_week BETWEEN 1 AND 7),
    CONSTRAINT ck_training_availability_max CHECK (
        max_session_minutes IS NULL OR max_session_minutes BETWEEN 10 AND 360
    )
);

-- ---------------------------------------------------------------------------
-- Training plans
-- ---------------------------------------------------------------------------
CREATE TABLE training_plans (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                 UUID          NOT NULL,
    objective_type          VARCHAR(32)   NOT NULL,
    start_date              DATE          NOT NULL,
    end_date                DATE          NOT NULL,
    total_weeks             INTEGER       NOT NULL,
    weekly_mileage_target_km NUMERIC(6, 2),
    status                  VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE',
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_training_plans_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_training_plans_objective CHECK (objective_type IN (
        'RUN_FASTER', 'IMPROVE_ENDURANCE', 'INCREASE_DISTANCE', 'IMPROVE_PACE',
        'BREAK_RECORD', 'START_RUNNING', 'RETURN_TO_RUNNING', 'RACE_5K',
        'RACE_10K', 'RACE_HALF_MARATHON', 'RACE_MARATHON'
    )),
    CONSTRAINT ck_training_plans_status CHECK (status IN ('ACTIVE', 'COMPLETED', 'ARCHIVED')),
    CONSTRAINT ck_training_plans_weeks CHECK (total_weeks > 0),
    CONSTRAINT ck_training_plans_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_training_plans_mileage CHECK (
        weekly_mileage_target_km IS NULL OR weekly_mileage_target_km >= 0
    )
);

CREATE INDEX idx_training_plans_user_status ON training_plans (user_id, status);

CREATE TABLE training_weeks (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    training_plan_id    UUID          NOT NULL,
    week_number         INTEGER       NOT NULL,
    start_date          DATE          NOT NULL,
    end_date            DATE          NOT NULL,
    phase               VARCHAR(32)   NOT NULL,
    target_distance_km  NUMERIC(6, 2),
    target_sessions     INTEGER,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_training_weeks_plan FOREIGN KEY (training_plan_id)
        REFERENCES training_plans (id) ON DELETE CASCADE,
    CONSTRAINT uq_training_weeks_number UNIQUE (training_plan_id, week_number),
    CONSTRAINT ck_training_weeks_number CHECK (week_number > 0),
    CONSTRAINT ck_training_weeks_phase CHECK (phase IN (
        'BASE_BUILDING', 'DEVELOPMENT', 'SPECIFIC_PREPARATION', 'TAPERING', 'RECOVERY'
    )),
    CONSTRAINT ck_training_weeks_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_training_weeks_distance CHECK (
        target_distance_km IS NULL OR target_distance_km >= 0
    )
);

CREATE INDEX idx_training_weeks_plan ON training_weeks (training_plan_id);

CREATE TABLE planned_workouts (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    training_week_id         UUID          NOT NULL,
    user_id                  UUID          NOT NULL,
    scheduled_date           DATE          NOT NULL,
    workout_type             VARCHAR(32)   NOT NULL,
    planned_distance_km      NUMERIC(6, 2),
    estimated_duration_seconds INTEGER,
    target_pace_min_sec_per_km INTEGER,
    target_pace_max_sec_per_km INTEGER,
    intensity                VARCHAR(16),
    warmup_instructions      TEXT,
    main_instructions        TEXT,
    recovery_intervals       TEXT,
    cooldown_instructions    TEXT,
    purpose                  TEXT,
    coaching_explanation     TEXT,
    status                   VARCHAR(16)   NOT NULL DEFAULT 'PLANNED',
    created_at               TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at               TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_planned_workouts_week FOREIGN KEY (training_week_id)
        REFERENCES training_weeks (id) ON DELETE CASCADE,
    CONSTRAINT fk_planned_workouts_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_planned_workouts_type CHECK (workout_type IN (
        'EASY_RUN', 'RECOVERY_RUN', 'LONG_RUN', 'TEMPO_RUN', 'INTERVAL_TRAINING',
        'FARTLEK', 'THRESHOLD_TRAINING', 'REST_DAY', 'CROSS_TRAINING'
    )),
    CONSTRAINT ck_planned_workouts_intensity CHECK (
        intensity IS NULL OR intensity IN ('REST', 'EASY', 'MODERATE', 'HARD')
    ),
    CONSTRAINT ck_planned_workouts_status CHECK (status IN (
        'PLANNED', 'IN_PROGRESS', 'COMPLETED', 'MISSED', 'SKIPPED'
    )),
    CONSTRAINT ck_planned_workouts_distance CHECK (
        planned_distance_km IS NULL OR planned_distance_km >= 0
    ),
    CONSTRAINT ck_planned_workouts_duration CHECK (
        estimated_duration_seconds IS NULL OR estimated_duration_seconds >= 0
    ),
    CONSTRAINT ck_planned_workouts_pace CHECK (
        (target_pace_min_sec_per_km IS NULL OR target_pace_min_sec_per_km > 0)
        AND (target_pace_max_sec_per_km IS NULL OR target_pace_max_sec_per_km > 0)
        AND (
            target_pace_min_sec_per_km IS NULL
            OR target_pace_max_sec_per_km IS NULL
            OR target_pace_max_sec_per_km >= target_pace_min_sec_per_km
        )
    )
);

CREATE INDEX idx_planned_workouts_user_date ON planned_workouts (user_id, scheduled_date);
CREATE INDEX idx_planned_workouts_week ON planned_workouts (training_week_id);

-- ---------------------------------------------------------------------------
-- Completed workouts, GPS, feedback
-- ---------------------------------------------------------------------------
CREATE TABLE completed_workouts (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id               UUID          NOT NULL,
    planned_workout_id    UUID,
    started_at            TIMESTAMPTZ   NOT NULL,
    finished_at           TIMESTAMPTZ,
    distance_km           NUMERIC(8, 3) NOT NULL,
    duration_seconds      INTEGER       NOT NULL,
    avg_pace_sec_per_km   INTEGER,
    avg_heart_rate        INTEGER,
    elevation_gain_m      NUMERIC(8, 2),
    source                VARCHAR(16)   NOT NULL DEFAULT 'GPS',
    route_polyline        TEXT,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_completed_workouts_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_completed_workouts_planned FOREIGN KEY (planned_workout_id)
        REFERENCES planned_workouts (id) ON DELETE SET NULL,
    CONSTRAINT ck_completed_workouts_source CHECK (source IN ('GPS', 'MANUAL')),
    CONSTRAINT ck_completed_workouts_distance CHECK (distance_km >= 0),
    CONSTRAINT ck_completed_workouts_duration CHECK (duration_seconds >= 0),
    CONSTRAINT ck_completed_workouts_pace CHECK (
        avg_pace_sec_per_km IS NULL OR avg_pace_sec_per_km > 0
    ),
    CONSTRAINT ck_completed_workouts_hr CHECK (
        avg_heart_rate IS NULL OR avg_heart_rate BETWEEN 30 AND 250
    ),
    CONSTRAINT ck_completed_workouts_dates CHECK (
        finished_at IS NULL OR finished_at >= started_at
    )
);

CREATE INDEX idx_completed_workouts_user_started
    ON completed_workouts (user_id, started_at DESC);
CREATE INDEX idx_completed_workouts_planned
    ON completed_workouts (planned_workout_id);

CREATE TABLE workout_gps_points (
    id                   BIGSERIAL PRIMARY KEY,
    completed_workout_id UUID          NOT NULL,
    sequence_number      INTEGER       NOT NULL,
    latitude             NUMERIC(9, 6) NOT NULL,
    longitude            NUMERIC(9, 6) NOT NULL,
    elevation_m          NUMERIC(8, 2),
    accuracy_m           NUMERIC(8, 2),
    recorded_at          TIMESTAMPTZ   NOT NULL,
    CONSTRAINT fk_workout_gps_points_workout FOREIGN KEY (completed_workout_id)
        REFERENCES completed_workouts (id) ON DELETE CASCADE,
    CONSTRAINT uq_workout_gps_points_sequence UNIQUE (completed_workout_id, sequence_number),
    CONSTRAINT ck_workout_gps_points_sequence CHECK (sequence_number >= 0),
    CONSTRAINT ck_workout_gps_points_lat CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_workout_gps_points_lon CHECK (longitude BETWEEN -180 AND 180)
);

CREATE INDEX idx_workout_gps_points_workout ON workout_gps_points (completed_workout_id);

CREATE TABLE workout_feedback (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    completed_workout_id UUID        NOT NULL,
    rpe                  INTEGER     NOT NULL,
    tiredness            INTEGER,
    recovery             INTEGER,
    pain                 BOOLEAN     NOT NULL DEFAULT FALSE,
    pain_details         TEXT,
    comments             TEXT,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_workout_feedback_workout FOREIGN KEY (completed_workout_id)
        REFERENCES completed_workouts (id) ON DELETE CASCADE,
    CONSTRAINT uq_workout_feedback_workout UNIQUE (completed_workout_id),
    CONSTRAINT ck_workout_feedback_rpe CHECK (rpe BETWEEN 1 AND 10),
    CONSTRAINT ck_workout_feedback_tiredness CHECK (
        tiredness IS NULL OR tiredness BETWEEN 1 AND 10
    ),
    CONSTRAINT ck_workout_feedback_recovery CHECK (
        recovery IS NULL OR recovery BETWEEN 1 AND 10
    )
);

-- ---------------------------------------------------------------------------
-- Performance analytics
-- ---------------------------------------------------------------------------
CREATE TABLE performance_metrics (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id               UUID          NOT NULL,
    metric_date           DATE          NOT NULL,
    weekly_distance_km    NUMERIC(8, 2),
    avg_pace_sec_per_km   INTEGER,
    longest_run_km        NUMERIC(8, 2),
    consistency_pct       NUMERIC(5, 2),
    training_load         NUMERIC(8, 2),
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT fk_performance_metrics_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_performance_metrics_user_date UNIQUE (user_id, metric_date),
    CONSTRAINT ck_performance_metrics_consistency CHECK (
        consistency_pct IS NULL OR (consistency_pct >= 0 AND consistency_pct <= 100)
    )
);

CREATE INDEX idx_performance_metrics_user_date
    ON performance_metrics (user_id, metric_date DESC);

CREATE TABLE personal_records (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id              UUID        NOT NULL,
    distance_label       VARCHAR(16) NOT NULL,
    time_seconds         INTEGER     NOT NULL,
    achieved_on          DATE        NOT NULL,
    completed_workout_id UUID,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_personal_records_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_personal_records_workout FOREIGN KEY (completed_workout_id)
        REFERENCES completed_workouts (id) ON DELETE SET NULL,
    CONSTRAINT uq_personal_records_distance UNIQUE (user_id, distance_label),
    CONSTRAINT ck_personal_records_distance CHECK (distance_label IN (
        'ONE_K', 'FIVE_K', 'TEN_K', 'HALF_MARATHON', 'MARATHON', 'OTHER'
    )),
    CONSTRAINT ck_personal_records_time CHECK (time_seconds > 0)
);

CREATE INDEX idx_personal_records_user ON personal_records (user_id);

-- ---------------------------------------------------------------------------
-- Adaptive training history
-- ---------------------------------------------------------------------------
CREATE TABLE training_adaptations (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                UUID        NOT NULL,
    training_plan_id       UUID,
    planned_workout_id     UUID,
    decision               VARCHAR(16) NOT NULL,
    reason                 TEXT        NOT NULL,
    previous_state         JSONB,
    updated_state          JSONB,
    parameters_changed     JSONB       NOT NULL DEFAULT '[]'::jsonb,
    safety_considerations  TEXT,
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_training_adaptations_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_training_adaptations_plan FOREIGN KEY (training_plan_id)
        REFERENCES training_plans (id) ON DELETE CASCADE,
    CONSTRAINT fk_training_adaptations_workout FOREIGN KEY (planned_workout_id)
        REFERENCES planned_workouts (id) ON DELETE SET NULL,
    CONSTRAINT ck_training_adaptations_decision CHECK (decision IN (
        'MAINTAIN', 'PROGRESS', 'REDUCE', 'RECOVER', 'REASSESS'
    ))
);

CREATE INDEX idx_training_adaptations_user_created
    ON training_adaptations (user_id, created_at DESC);
CREATE INDEX idx_training_adaptations_plan
    ON training_adaptations (training_plan_id);

-- ---------------------------------------------------------------------------
-- AI coach conversations
-- ---------------------------------------------------------------------------
CREATE TABLE coach_conversations (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID         NOT NULL,
    title      VARCHAR(160),
    language   VARCHAR(8)   NOT NULL DEFAULT 'en',
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT fk_coach_conversations_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX idx_coach_conversations_user_updated
    ON coach_conversations (user_id, updated_at DESC);

CREATE TABLE coach_messages (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID        NOT NULL,
    role            VARCHAR(16) NOT NULL,
    content         TEXT        NOT NULL,
    tool_name       VARCHAR(80),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_coach_messages_conversation FOREIGN KEY (conversation_id)
        REFERENCES coach_conversations (id) ON DELETE CASCADE,
    CONSTRAINT ck_coach_messages_role CHECK (role IN ('SYSTEM', 'USER', 'ASSISTANT', 'TOOL'))
);

CREATE INDEX idx_coach_messages_conversation
    ON coach_messages (conversation_id, created_at);
