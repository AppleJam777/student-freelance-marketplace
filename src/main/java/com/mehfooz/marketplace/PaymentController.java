package com.mehfooz.marketplace;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Controller
public class PaymentController {

    private static final Set<String> METHODS = Set.of("UPI", "Card", "Net banking");

    private final GigRepository gigRepository;
    private final UserRepository userRepository;
    private final GigApplicationRepository applicationRepository;
    private final PaymentRepository paymentRepository;

    public PaymentController(GigRepository gigRepository,
                             UserRepository userRepository,
                             GigApplicationRepository applicationRepository,
                             PaymentRepository paymentRepository) {
        this.gigRepository = gigRepository;
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.paymentRepository = paymentRepository;
    }

    private User currentClient(HttpSession session) {
        Long id = (Long) session.getAttribute("userId");
        if (id == null) return null;
        User user = userRepository.findById(id).orElse(null);
        return (user != null && user.getRole() == Role.CLIENT) ? user : null;
    }

    private Gig ownGig(Long id, User client) {
        Gig gig = gigRepository.findById(id).orElse(null);
        if (gig == null || !gig.getClient().getUserId().equals(client.getUserId())) return null;
        return gig;
    }

    @GetMapping("/gigs/{id}/pay")
    public String payPage(@PathVariable Long id, HttpSession session, Model model) {
        User client = currentClient(session);
        if (client == null) return "redirect:/login";
        Gig gig = ownGig(id, client);
        if (gig == null || gig.getStatus() == GigStatus.OPEN) return "redirect:/my-gigs";

        Optional<GigApplication> accepted =
                applicationRepository.findByGigAndStatus(gig, ApplicationStatus.ACCEPTED);
        if (accepted.isEmpty()) return "redirect:/my-gigs";

        model.addAttribute("gig", gig);
        model.addAttribute("freelancer", accepted.get().getFreelancer());
        model.addAttribute("payment", paymentRepository.findByGig(gig).orElse(null));
        model.addAttribute("methods", METHODS);
        return "pay";
    }

    @PostMapping("/gigs/{id}/pay")
    public String pay(@PathVariable Long id, @RequestParam String method, HttpSession session) {
        User client = currentClient(session);
        if (client == null) return "redirect:/login";
        Gig gig = ownGig(id, client);
        if (gig == null || gig.getStatus() != GigStatus.ASSIGNED) return "redirect:/my-gigs";
        if (!METHODS.contains(method) || paymentRepository.existsByGig(gig)) {
            return "redirect:/gigs/" + id + "/pay";
        }

        Optional<GigApplication> accepted =
                applicationRepository.findByGigAndStatus(gig, ApplicationStatus.ACCEPTED);
        if (accepted.isEmpty()) return "redirect:/my-gigs";

        Payment p = new Payment();
        p.setGig(gig);
        p.setClient(client);
        p.setFreelancer(accepted.get().getFreelancer());
        p.setAmount(gig.getBudget() == null ? BigDecimal.ZERO : gig.getBudget());
        p.setMethod(method);
        p.setReference("TXN" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        paymentRepository.save(p);

        return "redirect:/gigs/" + id + "/pay";
    }

    @PostMapping("/gigs/{id}/close")
    public String close(@PathVariable Long id, HttpSession session) {
        User client = currentClient(session);
        if (client == null) return "redirect:/login";
        Gig gig = ownGig(id, client);
        if (gig == null || gig.getStatus() != GigStatus.ASSIGNED) return "redirect:/my-gigs";

        if (!paymentRepository.existsByGig(gig)) {
            return "redirect:/gigs/" + id + "/pay?unpaid";
        }

        gig.setStatus(GigStatus.COMPLETED);
        gigRepository.save(gig);
        return "redirect:/my-gigs";
    }
}
