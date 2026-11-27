package com.pacepilot.workout;

import com.pacepilot.adaptation.AdaptationService;
import com.pacepilot.common.error.ConflictException;
import com.pacepilot.common.error.ResourceNotFoundException;
import com.pacepilot.performance.PersonalRecordService;
import com.pacepilot.training.PlannedWorkout;
import com.pacepilot.training.PlannedWorkoutRepository;
import com.pacepilot.training.WorkoutStatus;
import com.pacepilot.training.WorkoutType;
import com.pacepilot.user.User;
import com.pacepilot.workout.dto.CompletedWorkoutRequest;
import com.pacepilot.workout.dto.CompletedWorkoutResponse;
import com.pacepilot.workout.dto.GpsPointRequest;
import com.pacepilot.workout.dto.GpsPointResponse;
import com.pacepilot.workout.dto.WorkoutFeedbackRequest;
import com.pacepilot.workout.dto.WorkoutFeedbackResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CompletedWorkoutService {

    private final CompletedWorkoutRepository completedWorkoutRepository;
    private final WorkoutGpsPointRepository gpsPointRepository;
    private final WorkoutFeedbackRepository feedbackRepository;
    private final PlannedWorkoutRepository plannedWorkoutRepository;
    private final PersonalRecordService personalRecordService;
    private final AdaptationService adaptationService;

    public CompletedWorkoutService(CompletedWorkoutRepository completedWorkoutRepository,
                                   WorkoutGpsPointRepository gpsPointRepository,
                                   WorkoutFeedbackRepository feedbackRepository,
                                   PlannedWorkoutRepository plannedWorkoutRepository,
                                   PersonalRecordService personalRecordService,
                                   AdaptationService adaptationService) {
        this.completedWorkoutRepository = completedWorkoutRepository;
        this.gpsPointRepository = gpsPointRepository;
        this.feedbackRepository = feedbackRepository;
        this.plannedWorkoutRepository = plannedWorkoutRepository;
        this.personalRecordService = personalRecordService;
        this.adaptationService = adaptationService;
    }

    public CompletedWorkoutResponse create(User user, CompletedWorkoutRequest request) {
        CompletedWorkout existing = completedWorkoutRepository
            .findByUser_IdAndClientWorkoutId(user.getId(), request.clientWorkoutId())
            .orElse(null);
        if (existing != null) {
            return toResponse(existing, true);
        }

        validate(request);
        PlannedWorkout planned = planned(request.plannedWorkoutId(), user);
        if (planned != null) {
            if (planned.getWorkoutType() == WorkoutType.REST_DAY) {
                throw new IllegalArgumentException("A rest day cannot be recorded as a workout");
            }
            if (planned.getStatus() == WorkoutStatus.COMPLETED) {
                throw new ConflictException("Planned workout is already completed");
            }
        }

        CompletedWorkout workout = new CompletedWorkout();
        workout.setUser(user);
        workout.setPlannedWorkout(planned);
        workout.setClientWorkoutId(request.clientWorkoutId());
        workout.setStartedAt(request.startedAt());
        workout.setFinishedAt(request.finishedAt());
        workout.setDistanceKm(request.distanceKm());
        workout.setDurationSeconds(request.durationSeconds());
        workout.setAvgPaceSecPerKm(averagePace(request));
        workout.setAvgHeartRate(request.avgHeartRate());
        workout.setElevationGainM(request.elevationGainM());
        workout.setSource(request.source());
        workout.setRoutePolyline(blankToNull(request.routePolyline()));
        completedWorkoutRepository.saveAndFlush(workout);

        if (request.source() == WorkoutSource.GPS && request.gpsPoints() != null) {
            List<WorkoutGpsPoint> points = new ArrayList<>(request.gpsPoints().size());
            int sequence = 0;
            for (GpsPointRequest point : request.gpsPoints()) {
                WorkoutGpsPoint entity = new WorkoutGpsPoint();
                entity.setCompletedWorkout(workout);
                entity.setSequenceNumber(sequence++);
                entity.setLatitude(point.latitude());
                entity.setLongitude(point.longitude());
                entity.setElevationM(point.elevationM());
                entity.setAccuracyM(point.accuracyM());
                entity.setRecordedAt(point.recordedAt());
                points.add(entity);
            }
            gpsPointRepository.saveAllAndFlush(points);
        }

        if (planned != null) {
            planned.setStatus(WorkoutStatus.COMPLETED);
            plannedWorkoutRepository.saveAndFlush(planned);
        }

        personalRecordService.updateForWorkout(user, workout);
        return toResponse(workout, true);
    }

    public CompletedWorkoutResponse completePlanned(User user, UUID plannedWorkoutId,
                                                    CompletedWorkoutRequest request) {
        CompletedWorkoutRequest normalized = new CompletedWorkoutRequest(
            request.clientWorkoutId(),
            plannedWorkoutId,
            request.startedAt(),
            request.finishedAt(),
            request.distanceKm(),
            request.durationSeconds(),
            request.avgHeartRate(),
            request.elevationGainM(),
            request.source(),
            request.routePolyline(),
            request.gpsPoints()
        );
        return create(user, normalized);
    }

    @Transactional(readOnly = true)
    public List<CompletedWorkoutResponse> history(User user, int limit) {
        int safeLimit = Math.max(1, Math.min(100, limit));
        return completedWorkoutRepository
            .findByUser_IdOrderByStartedAtDesc(user.getId(), PageRequest.of(0, safeLimit))
            .stream()
            .map(workout -> toResponse(workout, false))
            .toList();
    }

    @Transactional(readOnly = true)
    public CompletedWorkoutResponse get(User user, UUID workoutId) {
        return toResponse(owned(user, workoutId), true);
    }

    public WorkoutFeedbackResponse saveFeedback(User user, UUID workoutId,
                                                WorkoutFeedbackRequest request) {
        CompletedWorkout workout = owned(user, workoutId);
        WorkoutFeedback feedback = feedbackRepository.findByCompletedWorkout_Id(workout.getId())
            .orElseGet(() -> {
                WorkoutFeedback created = new WorkoutFeedback();
                created.setCompletedWorkout(workout);
                return created;
            });

        boolean pain = Boolean.TRUE.equals(request.pain());
        feedback.setRpe(request.rpe());
        feedback.setTiredness(request.tiredness());
        feedback.setRecovery(request.recovery());
        feedback.setPain(pain);
        feedback.setPainDetails(pain ? blankToNull(request.painDetails()) : null);
        feedback.setComments(blankToNull(request.comments()));
        feedbackRepository.saveAndFlush(feedback);
        adaptationService.adaptAfterFeedback(user);
        return toFeedbackResponse(feedback);
    }

    private void validate(CompletedWorkoutRequest request) {
        if (request.finishedAt().isBefore(request.startedAt())) {
            throw new IllegalArgumentException("finishedAt must not be before startedAt");
        }
        if (request.finishedAt().isAfter(Instant.now().plus(Duration.ofMinutes(5)))) {
            throw new IllegalArgumentException("finishedAt cannot be in the future");
        }
        boolean hasPoints = request.gpsPoints() != null && !request.gpsPoints().isEmpty();
        if (request.source() == WorkoutSource.GPS && (request.gpsPoints() == null
            || request.gpsPoints().size() < 2)) {
            throw new IllegalArgumentException(
                "A GPS workout requires at least two GPS points");
        }
        if (request.source() == WorkoutSource.MANUAL && hasPoints) {
            throw new IllegalArgumentException("A manual workout cannot include GPS points");
        }
    }

    private PlannedWorkout planned(UUID plannedWorkoutId, User user) {
        if (plannedWorkoutId == null) {
            return null;
        }
        return plannedWorkoutRepository.findByIdAndUser_Id(plannedWorkoutId, user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Planned workout not found"));
    }

    private CompletedWorkout owned(User user, UUID workoutId) {
        return completedWorkoutRepository.findByIdAndUser_Id(workoutId, user.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Completed workout not found"));
    }

    private Integer averagePace(CompletedWorkoutRequest request) {
        double distance = request.distanceKm().doubleValue();
        if (distance <= 0) {
            return null;
        }
        return (int) Math.round(request.durationSeconds() / distance);
    }

    private CompletedWorkoutResponse toResponse(CompletedWorkout workout, boolean includePoints) {
        List<GpsPointResponse> points = includePoints
            ? gpsPointRepository
                .findByCompletedWorkout_IdOrderBySequenceNumberAsc(workout.getId())
                .stream()
                .map(this::toPointResponse)
                .toList()
            : List.of();
        long pointCount = includePoints
            ? points.size()
            : gpsPointRepository.countByCompletedWorkout_Id(workout.getId());
        WorkoutFeedbackResponse feedback = feedbackRepository
            .findByCompletedWorkout_Id(workout.getId())
            .map(this::toFeedbackResponse)
            .orElse(null);
        return new CompletedWorkoutResponse(
            workout.getId(),
            workout.getClientWorkoutId(),
            workout.getPlannedWorkout() == null ? null : workout.getPlannedWorkout().getId(),
            workout.getStartedAt(),
            workout.getFinishedAt(),
            workout.getDistanceKm(),
            workout.getDurationSeconds(),
            workout.getAvgPaceSecPerKm(),
            workout.getAvgHeartRate(),
            workout.getElevationGainM(),
            workout.getSource(),
            workout.getRoutePolyline(),
            (int) pointCount,
            points,
            feedback,
            workout.getCreatedAt()
        );
    }

    private GpsPointResponse toPointResponse(WorkoutGpsPoint point) {
        return new GpsPointResponse(
            point.getId(),
            point.getSequenceNumber(),
            point.getLatitude(),
            point.getLongitude(),
            point.getElevationM(),
            point.getAccuracyM(),
            point.getRecordedAt()
        );
    }

    private WorkoutFeedbackResponse toFeedbackResponse(WorkoutFeedback feedback) {
        return new WorkoutFeedbackResponse(
            feedback.getId(),
            feedback.getRpe(),
            feedback.getTiredness(),
            feedback.getRecovery(),
            feedback.getPain(),
            feedback.getPainDetails(),
            feedback.getComments(),
            feedback.getCreatedAt(),
            feedback.getUpdatedAt()
        );
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
