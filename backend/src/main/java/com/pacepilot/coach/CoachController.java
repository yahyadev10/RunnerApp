package com.pacepilot.coach;

import com.pacepilot.coach.dto.CoachChatRequest;
import com.pacepilot.coach.dto.CoachChatResponse;
import com.pacepilot.coach.dto.CoachConversationResponse;
import com.pacepilot.coach.dto.CoachStatusResponse;
import com.pacepilot.user.User;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/coach")
public class CoachController {

    private final CoachService coachService;

    public CoachController(CoachService coachService) {
        this.coachService = coachService;
    }

    @GetMapping("/status")
    public CoachStatusResponse status() {
        return coachService.status();
    }

    @PostMapping("/chat")
    public CoachChatResponse chat(@AuthenticationPrincipal User user,
                                  @Valid @RequestBody CoachChatRequest request) {
        return coachService.chat(user, request);
    }

    @GetMapping("/conversations")
    public List<CoachConversationResponse> conversations(
        @AuthenticationPrincipal User user,
        @RequestParam(defaultValue = "20") int limit
    ) {
        return coachService.conversations(user, limit);
    }

    @GetMapping("/conversations/{conversationId}")
    public CoachConversationResponse conversation(
        @AuthenticationPrincipal User user,
        @PathVariable UUID conversationId
    ) {
        return coachService.conversation(user, conversationId);
    }
}
