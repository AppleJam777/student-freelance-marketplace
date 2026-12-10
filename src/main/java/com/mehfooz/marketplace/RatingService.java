package com.mehfooz.marketplace;

import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class RatingService {

    private final ReviewRepository reviewRepository;

    public RatingService(ReviewRepository reviewRepository) {
        this.reviewRepository = reviewRepository;
    }

    // Returns null when the freelancer has no reviews yet
    public RatingInfo forFreelancer(User freelancer) {
        long count = reviewRepository.countByFreelancer(freelancer);
        if (count == 0) return null;
        Double avg = reviewRepository.averageRating(freelancer);
        return new RatingInfo(avg == null ? 0 : avg, count);
    }

    public Map<Long, RatingInfo> forFreelancers(Collection<User> freelancers) {
        Map<Long, RatingInfo> map = new HashMap<>();
        for (User f : freelancers) {
            if (!map.containsKey(f.getUserId())) {
                RatingInfo info = forFreelancer(f);
                if (info != null) map.put(f.getUserId(), info);
            }
        }
        return map;
    }

    public List<Review> reviewsFor(User freelancer) {
        return reviewRepository.findByFreelancerOrderByCreatedAtDesc(freelancer);
    }
}
