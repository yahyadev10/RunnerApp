package com.pacepilot.onboarding;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "training_availability")
@Getter
@Setter
@NoArgsConstructor
public class TrainingAvailability {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "runner_profile_id", nullable = false, unique = true)
    private RunnerProfile runnerProfile;

    @Column(name = "training_days_per_week", nullable = false)
    private Integer trainingDaysPerWeek;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "preferred_training_days", nullable = false, columnDefinition = "jsonb")
    private List<String> preferredTrainingDays = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "rest_days", nullable = false, columnDefinition = "jsonb")
    private List<String> restDays = new ArrayList<>();

    @Column(name = "max_session_minutes")
    private Integer maxSessionMinutes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
