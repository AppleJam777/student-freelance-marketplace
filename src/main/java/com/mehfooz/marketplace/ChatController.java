package com.mehfooz.marketplace;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.format.DateTimeFormatter;
import java.util.List;

@Controller
public class ChatController {

    public record MessageView(String sender, String content, String time, boolean mine) {}

    private final GigRepository gigRepository;
    private final UserRepository userRepository;
    private final GigApplicationRepository applicationRepository;
    private final ChatMessageRepository messageRepository;

    public ChatController(GigRepository gigRepository,
                          UserRepository userRepository,
                          GigApplicationRepository applicationRepository,
                          ChatMessageRepository messageRepository) {
        this.gigRepository = gigRepository;
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.messageRepository = messageRepository;
    }

    private User currentUser(HttpSession session) {
        Long id = (Long) session.getAttribute("userId");
        return id == null ? null : userRepository.findById(id).orElse(null);
    }

    // A thread belongs to one gig and one freelancer.
    private boolean canChat(Gig gig, User user, User freelancer) {
        if (freelancer.getRole() != Role.FREELANCER) return false;

        boolean isClient = gig.getClient().getUserId().equals(user.getUserId());
        if (isClient) return true;

        boolean isThatFreelancer = freelancer.getUserId().equals(user.getUserId());
        if (!isThatFreelancer) return false;

        if (gig.getStatus() == GigStatus.OPEN) return true;
        return applicationRepository.findByGigAndStatus(gig, ApplicationStatus.ACCEPTED)
                .map(a -> a.getFreelancer().getUserId().equals(user.getUserId()))
                .orElse(false);
    }

    @GetMapping("/gigs/{id}/chat/{fid}")
    public String chatPage(@PathVariable Long id, @PathVariable Long fid,
                           HttpSession session, Model model) {
        User user = currentUser(session);
        if (user == null) return "redirect:/login";
        Gig gig = gigRepository.findById(id).orElse(null);
        User freelancer = userRepository.findById(fid).orElse(null);
        if (gig == null || freelancer == null || !canChat(gig, user, freelancer)) {
            return "redirect:/dashboard";
        }

        boolean isClient = gig.getClient().getUserId().equals(user.getUserId());
        model.addAttribute("gig", gig);
        model.addAttribute("freelancerId", fid);
        model.addAttribute("partner", isClient ? freelancer.getName() : gig.getClient().getName());
        return "chat";
    }

    @PostMapping("/gigs/{id}/chat/{fid}")
    public String send(@PathVariable Long id, @PathVariable Long fid,
                       @RequestParam String content, HttpSession session) {
        User user = currentUser(session);
        if (user == null) return "redirect:/login";
        Gig gig = gigRepository.findById(id).orElse(null);
        User freelancer = userRepository.findById(fid).orElse(null);
        if (gig == null || freelancer == null || !canChat(gig, user, freelancer)) {
            return "redirect:/dashboard";
        }

        String text = content.trim();
        if (!text.isEmpty() && text.length() <= 1000) {
            ChatMessage m = new ChatMessage();
            m.setGig(gig);
            m.setFreelancer(freelancer);
            m.setSender(user);
            m.setContent(text);
            messageRepository.save(m);
        }
        return "redirect:/gigs/" + id + "/chat/" + fid;
    }

    @GetMapping("/gigs/{id}/chat/{fid}/messages")
    @ResponseBody
    public List<MessageView> messages(@PathVariable Long id, @PathVariable Long fid,
                                      HttpSession session) {
        User user = currentUser(session);
        Gig gig = gigRepository.findById(id).orElse(null);
        User freelancer = userRepository.findById(fid).orElse(null);
        if (user == null || gig == null || freelancer == null || !canChat(gig, user, freelancer)) {
            return List.of();
        }

        DateTimeFormatter f = DateTimeFormatter.ofPattern("dd MMM, HH:mm");
        return messageRepository.findByGigAndFreelancerOrderBySentAtAsc(gig, freelancer).stream()
                .map(m -> new MessageView(
                        m.getSender().getName(),
                        m.getContent(),
                        m.getSentAt().format(f),
                        m.getSender().getUserId().equals(user.getUserId())))
                .toList();
    }

    // Client's inbox: who has messaged about this gig
    @GetMapping("/gigs/{id}/messages")
    public String inbox(@PathVariable Long id, HttpSession session, Model model) {
        User user = currentUser(session);
        if (user == null || user.getRole() != Role.CLIENT) return "redirect:/login";
        Gig gig = gigRepository.findById(id).orElse(null);
        if (gig == null || !gig.getClient().getUserId().equals(user.getUserId())) {
            return "redirect:/my-gigs";
        }

        model.addAttribute("gig", gig);
        model.addAttribute("freelancers", messageRepository.findFreelancersByGig(gig));
        return "gig-messages";
    }
}