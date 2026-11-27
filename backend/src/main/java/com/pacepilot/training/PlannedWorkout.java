package com.pacepilot.training;

import com.pacepilot.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "planned_workouts")
@Getter
@Setter
@NoArgsConstructor
public class PlannedWorkout {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "training_week_id", nullable = false)
    private TrainingWeek trainingWeek;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "scheduled_date", nullable = false)
    private LocalDate scheduledDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "workout_type", nullable = false, length = 32)
    private WorkoutType workoutType;

    @Column(name = "planned_distance_km", precision = 6, scale = 2)
    private BigDecimal plannedDistanceKm;

    @Column(name = "estimated_duration_seconds")
    private Integer estimatedDurationSeconds;

    @Column(name = "target_pace_min_sec_per_km")
    private Integer targetPaceMinSecPerKm;

    @Column(name = "target_pace_max_sec_per_km")
    private Integer targetPaceMaxSecPerKm;

    @Enumerated(EnumType.STRING)
    @Column(name = "intensity", length = 16)
    private WorkoutIntensity intensity;

    @Column(name = "warmup_instructions", columnDefinition = "text")
    private String warmupInstructions;

    @Column(name = "main_instructions", columnDefinition = "text")
    private String mainInstructions;

    @Column(name = "recovery_intervals", columnDefinition = "text")
    private String recoveryIntervals;

    @Column(name = "cooldown_instructions", columnDefinition = "text")
    private String cooldownInstructions;

    @Column(columnDefinition = "text")
    private String purpose;

    @Column(name = "coaching_explanation", columnDefinition = "text")
    private String coachingExplanation;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private WorkoutStatus status = WorkoutStatus.PLANNED;

    @Column(name = "created_at", nullable = false, updatable = false)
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
