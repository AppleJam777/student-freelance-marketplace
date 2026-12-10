package com.mehfooz.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByGig(Gig gig);
    boolean existsByGig(Gig gig);
}