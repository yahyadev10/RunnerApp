package com.pacepilot.onboarding;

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
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "runner_profiles")
@Getter
@Setter
@NoArgsConstructor
public class RunnerProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    private Integer age;

    @Column(name = "weight_kg", precision = 5, scale = 2)
    private BigDecimal weightKg;

    @Column(name = "height_cm", precision = 5, scale = 2)
    private BigDecimal heightCm;

    @Column(name = "preferred_language", nullable = false, length = 8)
    private String preferredLanguage = "en";

    @Column(name = "time_zone", nullable = false, length = 64)
    private String timeZone = "UTC";

    @Enumerated(EnumType.STRING)
    @Column(name = "experience_level", length = 32)
    private ExperienceLevel experienceLevel;

    @Column(name = "experience_months")
    private Integer experienceMonths;

    @Column(name = "weekly_frequency")
    private Integer weeklyFrequency;

    @Column(name = "avg_weekly_distance_km", precision = 6, scale = 2)
    private BigDecimal avgWeeklyDistanceKm;

    @Column(name = "comfortable_distance_km", precision = 6, scale = 2)
    private BigDecimal comfortableDistanceKm;

    @Column(name = "fatigue_level")
    private Integer fatigueLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "recovery_status", length = 16)
    private RecoveryStatus recoveryStatus;

    @Column(columnDefinition = "text")
    private String injuries;

    @Column(name = "current_pain", columnDefinition = "text")
    private String currentPain;

    @Column(name = "sleep_hours", precision = 4, scale = 1)
    private BigDecimal sleepHours;

    @Column(name = "onboarding_completed_at")
    private Instant onboardingCompletedAt;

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
