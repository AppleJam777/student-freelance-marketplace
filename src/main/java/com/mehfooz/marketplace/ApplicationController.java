package com.mehfooz.marketplace;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class ApplicationController {

    private final GigRepository gigRepository;
    private final UserRepository userRepository;
    private final GigApplicationRepository applicationRepository;
    private final RatingService ratingService;

    public ApplicationController(GigRepository gigRepository,
                                 UserRepository userRepository,
                                 GigApplicationRepository applicationRepository,
                                 RatingService ratingService) {
        this.gigRepository = gigRepository;
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.ratingService = ratingService;
    }

    private User currentUser(HttpSession session) {
        Long id = (Long) session.getAttribute("userId");
        return id == null ? null : userRepository.findById(id).orElse(null);
    }

    @GetMapping("/gigs/{id}")
    public String gigDetail(@PathVariable Long id, HttpSession session, Model model) {
        User user = currentUser(session);
        if (user == null) return "redirect:/login";

        Gig gig = gigRepository.findById(id).orElse(null);
        if (gig == null) return "redirect:/gigs";

        model.addAttribute("gig", gig);
        model.addAttribute("role", user.getRole().name());
        model.addAttribute("alreadyApplied", applicationRepository.existsByGigAndFreelancer(gig, user));
        return "gig-detail";
    }

    @PostMapping("/gigs/{id}/apply")
    public String apply(@PathVariable Long id, @RequestParam String proposal, HttpSession session) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.FREELANCER) return "redirect:/login";

        Gig gig = gigRepository.findById(id).orElse(null);
        if (gig == null || gig.getStatus() != GigStatus.OPEN) return "redirect:/gigs";

        if (!applicationRepository.existsByGigAndFreelancer(gig, user)) {
            GigApplication app = new GigApplication();
            app.setGig(gig);
            app.setFreelancer(user);
            app.setProposal(proposal);
            applicationRepository.save(app);
        }
        return "redirect:/my-applications";
    }

    @GetMapping("/my-applications")
    public String myApplications(HttpSession session, Model model) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.FREELANCER) return "redirect:/login";

        model.addAttribute("applications", applicationRepository.findByFreelancerOrderByAppliedAtDesc(user));
        return "my-applications";
    }

    @GetMapping("/my-gigs")
    public String myGigs(HttpSession session, Model model) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.CLIENT) return "redirect:/login";

        model.addAttribute("gigs", gigRepository.findByClientOrderByCreatedAtDesc(user));
        return "my-gigs";
    }

    @GetMapping("/gigs/{id}/applicants")
    public String applicants(@PathVariable Long id, HttpSession session, Model model) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.CLIENT) return "redirect:/login";

        Gig gig = gigRepository.findById(id).orElse(null);
        if (gig == null || !gig.getClient().getUserId().equals(user.getUserId())) {
            return "redirect:/my-gigs";
        }

        model.addAttribute("gig", gig);
        model.addAttribute("applications", applicationRepository.findByGigOrderByAppliedAtDesc(gig));
        model.addAttribute("ratings", ratingService.forFreelancers(
                applicationRepository.findByGigOrderByAppliedAtDesc(gig).stream()
                        .map(GigApplication::getFreelancer).toList()));
        return "gig-applicants";
    }

    @PostMapping("/applications/{id}/accept")
    public String accept(@PathVariable Long id, HttpSession session) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.CLIENT) return "redirect:/login";

        GigApplication app = applicationRepository.findById(id).orElse(null);
        if (app == null) return "redirect:/my-gigs";

        Gig gig = app.getGig();
        if (!gig.getClient().getUserId().equals(user.getUserId())) return "redirect:/my-gigs";

        if (gig.getStatus() == GigStatus.OPEN) {
            for (GigApplication other : applicationRepository.findByGigOrderByAppliedAtDesc(gig)) {
                if (other.getApplicationId().equals(app.getApplicationId())) {
                    other.setStatus(ApplicationStatus.ACCEPTED);
                } else if (other.getStatus() == ApplicationStatus.PENDING) {
                    other.setStatus(ApplicationStatus.REJECTED);
                }
                applicationRepository.save(other);
            }
            gig.setStatus(GigStatus.ASSIGNED);
            gigRepository.save(gig);
        }
        return "redirect:/gigs/" + gig.getGigId() + "/applicants";
    }

    @PostMapping("/applications/{id}/reject")
    public String reject(@PathVariable Long id, HttpSession session) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.CLIENT) return "redirect:/login";

        GigApplication app = applicationRepository.findById(id).orElse(null);
        if (app == null) return "redirect:/my-gigs";

        Gig gig = app.getGig();
        if (!gig.getClient().getUserId().equals(user.getUserId())) return "redirect:/my-gigs";

        if (app.getStatus() == ApplicationStatus.PENDING) {
            app.setStatus(ApplicationStatus.REJECTED);
            applicationRepository.save(app);
        }
        return "redirect:/gigs/" + gig.getGigId() + "/applicants";
    }
}