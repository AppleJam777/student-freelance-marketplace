package com.mehfooz.marketplace;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface GigApplicationRepository extends JpaRepository<GigApplication, Long> {
    boolean existsByGigAndFreelancer(Gig gig, User freelancer);
    List<GigApplication> findByGigOrderByAppliedAtDesc(Gig gig);
    List<GigApplication> findByFreelancerOrderByAppliedAtDesc(User freelancer);
    Optional<GigApplication> findByGigAndStatus(Gig gig, ApplicationStatus status);
}