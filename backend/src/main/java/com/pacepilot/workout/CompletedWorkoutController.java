package com.pacepilot.workout;

import com.pacepilot.user.User;
import com.pacepilot.workout.dto.CompletedWorkoutRequest;
import com.pacepilot.workout.dto.CompletedWorkoutResponse;
import com.pacepilot.workout.dto.WorkoutFeedbackRequest;
import com.pacepilot.workout.dto.WorkoutFeedbackResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workouts")
@Tag(name = "Completed workouts",
    description = "GPS and manual workout uploads, history and post-run feedback")
public class CompletedWorkoutController {

    private final CompletedWorkoutService completedWorkoutService;

    public CompletedWorkoutController(CompletedWorkoutService completedWorkoutService) {
        this.completedWorkoutService = completedWorkoutService;
    }

    @PostMapping
    public ResponseEntity<CompletedWorkoutResponse> create(
        @AuthenticationPrincipal User user,
        @Valid @RequestBody CompletedWorkoutRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(completedWorkoutService.create(user, request));
    }

    @PostMapping("/{plannedWorkoutId}/complete")
    public ResponseEntity<CompletedWorkoutResponse> complete(
        @AuthenticationPrincipal User user,
        @PathVariable UUID plannedWorkoutId,
        @Valid @RequestBody CompletedWorkoutRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(completedWorkoutService.completePlanned(user, plannedWorkoutId, request));
    }

    @GetMapping("/completed")
    public List<CompletedWorkoutResponse> history(
        @AuthenticationPrincipal User user,
        @RequestParam(defaultValue = "20") int limit
    ) {
        return completedWorkoutService.history(user, limit);
    }

    @GetMapping("/completed/{workoutId}")
    public CompletedWorkoutResponse get(
        @AuthenticationPrincipal User user,
        @PathVariable UUID workoutId
    ) {
        return completedWorkoutService.get(user, workoutId);
    }

    @PostMapping("/{workoutId}/feedback")
    public WorkoutFeedbackResponse feedback(
        @AuthenticationPrincipal User user,
        @PathVariable UUID workoutId,
        @Valid @RequestBody WorkoutFeedbackRequest request
    ) {
        return completedWorkoutService.saveFeedback(user, workoutId, request);
    }
}
