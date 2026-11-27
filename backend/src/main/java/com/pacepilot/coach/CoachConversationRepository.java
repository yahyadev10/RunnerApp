package com.pacepilot.coach;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CoachConversationRepository extends JpaRepository<CoachConversation, UUID> {

    List<CoachConversation> findByUser_IdOrderByUpdatedAtDesc(UUID userId, Pageable pageable);

    Optional<CoachConversation> findByIdAndUser_Id(UUID id, UUID userId);
}
