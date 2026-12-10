package com.mehfooz.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByGig(Gig gig);

    Optional<Review> findByGig(Gig gig);

    List<Review> findByFreelancerOrderByCreatedAtDesc(User freelancer);

    long countByFreelancer(User freelancer);

    @Query("select avg(r.rating) from Review r where r.freelancer = :freelancer")
    Double averageRating(@Param("freelancer") User freelancer);
}
