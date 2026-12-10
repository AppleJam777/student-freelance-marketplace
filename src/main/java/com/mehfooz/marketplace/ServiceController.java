package com.mehfooz.marketplace;
import java.util.List;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@Controller
public class ServiceController {

    private final ServiceOfferRepository serviceRepository;
    private final UserRepository userRepository;
    private final GigRepository gigRepository;
    private final GigApplicationRepository applicationRepository;
    private final RatingService ratingService;

    public ServiceController(ServiceOfferRepository serviceRepository,
                             UserRepository userRepository,
                             GigRepository gigRepository,
                             GigApplicationRepository applicationRepository,
                             RatingService ratingService) {
        this.serviceRepository = serviceRepository;
        this.userRepository = userRepository;
        this.gigRepository = gigRepository;
        this.applicationRepository = applicationRepository;
        this.ratingService = ratingService;
    }

    private User currentUser(HttpSession session) {
        Long id = (Long) session.getAttribute("userId");
        return id == null ? null : userRepository.findById(id).orElse(null);
    }

    @GetMapping("/services")
    public String browse(@RequestParam(defaultValue = "") String keyword,
                         @RequestParam(defaultValue = "") String category,
                         HttpSession session, Model model) {
        if (currentUser(session) == null) return "redirect:/login";

        List<ServiceOffer> found = serviceRepository.search(category, keyword.trim());
        model.addAttribute("services", found);
        model.addAttribute("ratings", ratingService.forFreelancers(
                found.stream().map(ServiceOffer::getFreelancer).toList()));
        return "services";
    }

    @GetMapping("/services/{id}")
    public String detail(@PathVariable Long id, HttpSession session, Model model) {
        User user = currentUser(session);
        if (user == null) return "redirect:/login";

        ServiceOffer service = serviceRepository.findById(id).orElse(null);
        if (service == null) return "redirect:/services";

        model.addAttribute("service", service);
        model.addAttribute("role", user.getRole().name());
        model.addAttribute("rating", ratingService.forFreelancer(service.getFreelancer()));
        model.addAttribute("reviews", ratingService.reviewsFor(service.getFreelancer()));
        return "service-detail";
    }

    @GetMapping("/services/new")
    public String newServiceForm(HttpSession session, Model model) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.FREELANCER) return "redirect:/login";

        model.addAttribute("categories", Categories.ALL);
        return "new-service";
    }

    @PostMapping("/services")
    public String create(@RequestParam String title,
                         @RequestParam String description,
                         @RequestParam String category,
                         @RequestParam BigDecimal price,
                         HttpSession session) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.FREELANCER) return "redirect:/login";
        if (price.signum() <= 0) return "redirect:/services/new";

        ServiceOffer s = new ServiceOffer();
        s.setFreelancer(user);
        s.setTitle(title.trim());
        s.setDescription(description.trim());
        s.setCategory(Categories.ALL.contains(category) ? category : "Other");
        s.setPrice(price);
        serviceRepository.save(s);

        return "redirect:/my-services";
    }

    @GetMapping("/my-services")
    public String myServices(HttpSession session, Model model) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.FREELANCER) return "redirect:/login";

        model.addAttribute("services", serviceRepository.findByFreelancerOrderByCreatedAtDesc(user));
        return "my-services";
    }

    @PostMapping("/services/{id}/delete")
    public String delete(@PathVariable Long id, HttpSession session) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.FREELANCER) return "redirect:/login";

        ServiceOffer service = serviceRepository.findById(id).orElse(null);
        if (service != null && service.getFreelancer().getUserId().equals(user.getUserId())) {
            serviceRepository.delete(service);
        }
        return "redirect:/my-services";
    }

    @PostMapping("/services/{id}/hire")
    @Transactional
    public String hire(@PathVariable Long id,
                       @RequestParam String title,
                       @RequestParam String description,
                       @RequestParam BigDecimal budget,
                       HttpSession session) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.CLIENT) return "redirect:/login";

        ServiceOffer service = serviceRepository.findById(id).orElse(null);
        if (service == null) return "redirect:/services";
        if (budget.signum() <= 0) return "redirect:/services/" + id;

        Gig gig = new Gig();
        gig.setClient(user);
        gig.setTitle(title.trim());
        gig.setDescription(description.trim());
        gig.setBudget(budget);
        gig.setStatus(GigStatus.ASSIGNED);
        gigRepository.save(gig);

        GigApplication app = new GigApplication();
        app.setGig(gig);
        app.setFreelancer(service.getFreelancer());
        app.setProposal("Hired directly through the service: " + service.getTitle());
        app.setStatus(ApplicationStatus.ACCEPTED);
        applicationRepository.save(app);

        return "redirect:/gigs/" + gig.getGigId() + "/chat/" + service.getFreelancer().getUserId();
    }
}