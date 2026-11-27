package com.pacepilot.coach;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoachMessageRepository extends JpaRepository<CoachMessage, UUID> {

    List<CoachMessage> findByConversation_IdOrderByCreatedAtDesc(UUID conversationId,
                                                                 Pageable pageable);
}
