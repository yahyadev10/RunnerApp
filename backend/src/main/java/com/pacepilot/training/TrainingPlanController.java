package com.pacepilot.training;

import com.pacepilot.training.dto.TrainingPlanResponse;
import com.pacepilot.training.dto.TrainingWeekResponse;
import com.pacepilot.user.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/training-plans")
@Tag(name = "Training plans", description = "Deterministic multi-week training plan generation")
public class TrainingPlanController {

    private final TrainingPlanService trainingPlanService;

    public TrainingPlanController(TrainingPlanService trainingPlanService) {
        this.trainingPlanService = trainingPlanService;
    }

    @PostMapping("/generate")
    public ResponseEntity<TrainingPlanResponse> generate(@AuthenticationPrincipal User user) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(trainingPlanService.generate(user));
    }

    @GetMapping("/current")
    public TrainingPlanResponse current(@AuthenticationPrincipal User user) {
        return trainingPlanService.current(user);
    }

    @GetMapping("/{planId}")
    public TrainingPlanResponse get(@AuthenticationPrincipal User user,
                                    @PathVariable UUID planId) {
        return trainingPlanService.get(user, planId);
    }

    @GetMapping("/{planId}/weeks")
    public List<TrainingWeekResponse> weeks(@AuthenticationPrincipal User user,
                                            @PathVariable UUID planId) {
        return trainingPlanService.weeks(user, planId);
    }
}
