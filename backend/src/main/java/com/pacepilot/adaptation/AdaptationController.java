package com.pacepilot.adaptation;

import com.pacepilot.adaptation.dto.AdaptationResponse;
import com.pacepilot.user.User;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/adaptation")
public class AdaptationController {

    private final AdaptationService adaptationService;

    public AdaptationController(AdaptationService adaptationService) {
        this.adaptationService = adaptationService;
    }

    @PostMapping("/analyze")
    @ResponseStatus(HttpStatus.CREATED)
    public AdaptationResponse analyze(@AuthenticationPrincipal User user) {
        return adaptationService.analyze(user);
    }

    @GetMapping("/history")
    public List<AdaptationResponse> history(
        @AuthenticationPrincipal User user,
        @RequestParam(defaultValue = "20") int limit
    ) {
        return adaptationService.history(user, limit);
    }
}
