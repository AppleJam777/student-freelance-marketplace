package com.mehfooz.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findByGigAndFreelancerOrderBySentAtAsc(Gig gig, User freelancer);

    @Query("select distinct m.freelancer from ChatMessage m where m.gig = :gig")
    List<User> findFreelancersByGig(@Param("gig") Gig gig);
}
