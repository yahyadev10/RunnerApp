package com.pacepilot.onboarding;

import com.pacepilot.onboarding.dto.OnboardingRequest;
import com.pacepilot.onboarding.dto.OnboardingStatusResponse;
import com.pacepilot.user.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/onboarding")
@Tag(name = "Onboarding", description = "Runner profile, objectives, availability and constraints")
public class OnboardingController {

    private final OnboardingService onboardingService;

    public OnboardingController(OnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    @GetMapping("/status")
    public OnboardingStatusResponse status(@AuthenticationPrincipal User user) {
        return onboardingService.status(user);
    }

    @PutMapping("/draft")
    public OnboardingStatusResponse saveDraft(@AuthenticationPrincipal User user,
                                              @RequestBody OnboardingRequest request) {
        return onboardingService.saveDraft(user, request);
    }

    @PostMapping("/complete")
    public OnboardingStatusResponse complete(@AuthenticationPrincipal User user,
                                             @Valid @RequestBody OnboardingRequest request) {
        return onboardingService.complete(user, request);
    }
}
