package com.mehfooz.marketplace;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface ServiceOfferRepository extends JpaRepository<ServiceOffer, Long> {

    @Query("select s from ServiceOffer s " +
            "where (:category = '' or s.category = :category) " +
            "and (:keyword = '' or lower(s.title) like lower(concat('%', :keyword, '%'))) " +
            "order by s.createdAt desc")
    List<ServiceOffer> search(@Param("category") String category, @Param("keyword") String keyword);

    List<ServiceOffer> findByFreelancerOrderByCreatedAtDesc(User freelancer);
}