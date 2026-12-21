package lt_web.repository;

import java.util.List;
import java.util.Optional;
import lt_web.entity.SupportConversation;
import lt_web.entity.SupportConversationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupportConversationRepository extends JpaRepository<SupportConversation, Long> {
    Optional<SupportConversation> findByRoomCode(String roomCode);

    List<SupportConversation> findByCustomerIdOrderByLastMessageAtDescCreatedAtDesc(Integer customerId);

    List<SupportConversation> findByGuestTokenOrderByLastMessageAtDescCreatedAtDesc(String guestToken);

    @Query("""
            SELECT c FROM SupportConversation c
            WHERE (:status IS NULL OR c.status = :status)
              AND (:keyword IS NULL OR :keyword = ''
                   OR LOWER(c.roomCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(c.customerName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(c.customerEmail, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(c.topic, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(c.subject, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(c.productName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(c.lastMessagePreview, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY CASE
                WHEN c.status = lt_web.entity.SupportConversationStatus.OPEN THEN 0
                WHEN c.status = lt_web.entity.SupportConversationStatus.IN_PROGRESS THEN 1
                ELSE 2
            END,
            COALESCE(c.lastMessageAt, c.createdAt) DESC,
            c.id DESC
            """)
    List<SupportConversation> searchForAgent(
            @Param("status") SupportConversationStatus status,
            @Param("keyword") String keyword);

    long countByStatus(SupportConversationStatus status);

    @Query("SELECT COALESCE(SUM(c.unreadForAgent), 0) FROM SupportConversation c")
    long sumUnreadForAgent();
}
