package com.pacepilot.onboarding;

import com.pacepilot.onboarding.dto.OnboardingRequest;
import com.pacepilot.onboarding.dto.OnboardingStatusResponse;
import com.pacepilot.user.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/runner")
@Tag(name = "Runner profile", description = "Current runner profile and preferences")
public class RunnerProfileController {

    private final OnboardingService onboardingService;

    public RunnerProfileController(OnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    @GetMapping("/profile")
    public OnboardingStatusResponse profile(@AuthenticationPrincipal User user) {
        return onboardingService.status(user);
    }

    @PutMapping("/profile")
    public OnboardingStatusResponse updateProfile(@AuthenticationPrincipal User user,
                                                  @RequestBody OnboardingRequest request) {
        return onboardingService.saveDraft(user, request);
    }
}
