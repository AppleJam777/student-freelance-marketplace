package com.mehfooz.marketplace;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@Controller
public class ReviewController {

    private final GigRepository gigRepository;
    private final UserRepository userRepository;
    private final GigApplicationRepository applicationRepository;
    private final ReviewRepository reviewRepository;

    public ReviewController(GigRepository gigRepository,
                            UserRepository userRepository,
                            GigApplicationRepository applicationRepository,
                            ReviewRepository reviewRepository) {
        this.gigRepository = gigRepository;
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.reviewRepository = reviewRepository;
    }

    private User currentClient(HttpSession session) {
        Long id = (Long) session.getAttribute("userId");
        if (id == null) return null;
        User user = userRepository.findById(id).orElse(null);
        return (user != null && user.getRole() == Role.CLIENT) ? user : null;
    }

    @GetMapping("/gigs/{id}/review")
    public String reviewPage(@PathVariable Long id, HttpSession session, Model model) {
        User client = currentClient(session);
        if (client == null) return "redirect:/login";

        Gig gig = gigRepository.findById(id).orElse(null);
        if (gig == null || !gig.getClient().getUserId().equals(client.getUserId())
                || gig.getStatus() != GigStatus.COMPLETED) {
            return "redirect:/my-gigs";
        }

        Optional<GigApplication> accepted =
                applicationRepository.findByGigAndStatus(gig, ApplicationStatus.ACCEPTED);
        if (accepted.isEmpty()) return "redirect:/my-gigs";

        model.addAttribute("gig", gig);
        model.addAttribute("freelancer", accepted.get().getFreelancer());
        model.addAttribute("review", reviewRepository.findByGig(gig).orElse(null));
        return "review";
    }

    @PostMapping("/gigs/{id}/review")
    public String submit(@PathVariable Long id,
                         @RequestParam int rating,
                         @RequestParam(defaultValue = "") String comment,
                         HttpSession session) {
        User client = currentClient(session);
        if (client == null) return "redirect:/login";

        Gig gig = gigRepository.findById(id).orElse(null);
        if (gig == null || !gig.getClient().getUserId().equals(client.getUserId())
                || gig.getStatus() != GigStatus.COMPLETED) {
            return "redirect:/my-gigs";
        }
        if (rating < 1 || rating > 5 || reviewRepository.existsByGig(gig)) {
            return "redirect:/gigs/" + id + "/review";
        }

        Optional<GigApplication> accepted =
                applicationRepository.findByGigAndStatus(gig, ApplicationStatus.ACCEPTED);
        if (accepted.isEmpty()) return "redirect:/my-gigs";

        String text = comment.trim();
        if (text.length() > 1000) text = text.substring(0, 1000);

        Review r = new Review();
        r.setGig(gig);
        r.setClient(client);
        r.setFreelancer(accepted.get().getFreelancer());
        r.setRating(rating);
        r.setComment(text);
        reviewRepository.save(r);

        return "redirect:/gigs/" + id + "/review";
    }
}
