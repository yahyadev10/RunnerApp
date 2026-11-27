package com.pacepilot.training;

import com.pacepilot.training.dto.WorkoutResponse;
import com.pacepilot.user.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workouts")
@Tag(name = "Workouts", description = "Planned workouts for the active training plan")
public class WorkoutController {

    private final TrainingPlanService trainingPlanService;

    public WorkoutController(TrainingPlanService trainingPlanService) {
        this.trainingPlanService = trainingPlanService;
    }

    @GetMapping("/upcoming")
    public List<WorkoutResponse> upcoming(@AuthenticationPrincipal User user,
                                          @RequestParam(defaultValue = "14") int days) {
        return trainingPlanService.upcoming(user, days);
    }

    @GetMapping("/{workoutId}")
    public WorkoutResponse workout(@AuthenticationPrincipal User user,
                                   @PathVariable UUID workoutId) {
        return trainingPlanService.workout(user, workoutId);
    }
}
