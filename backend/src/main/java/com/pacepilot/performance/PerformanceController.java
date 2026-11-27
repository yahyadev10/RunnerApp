package com.pacepilot.performance;

import com.pacepilot.performance.dto.PerformanceSummaryResponse;
import com.pacepilot.performance.dto.PerformanceTrendsResponse;
import com.pacepilot.performance.dto.PersonalRecordResponse;
import com.pacepilot.user.User;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/performance")
@Tag(name = "Performance",
    description = "Real-data summaries, trends, workout comparisons and personal records")
public class PerformanceController {

    private final PerformanceService performanceService;

    public PerformanceController(PerformanceService performanceService) {
        this.performanceService = performanceService;
    }

    @GetMapping("/summary")
    public PerformanceSummaryResponse summary(
        @AuthenticationPrincipal User user,
        @RequestParam(defaultValue = "30D") String range
    ) {
        return performanceService.summary(user, PerformanceRange.from(range));
    }

    @GetMapping("/trends")
    public PerformanceTrendsResponse trends(
        @AuthenticationPrincipal User user,
        @RequestParam(defaultValue = "30D") String range
    ) {
        return performanceService.trends(user, PerformanceRange.from(range));
    }

    @GetMapping("/personal-records")
    public List<PersonalRecordResponse> personalRecords(
        @AuthenticationPrincipal User user
    ) {
        return performanceService.personalRecords(user);
    }
}
