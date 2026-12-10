package com.mehfooz.marketplace;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Controller
public class ChatController {

    public record MessageView(Long id, String sender, String content, String time,
                              boolean mine, String fileName) {}

    private static final Set<String> ALLOWED = Set.of(
            "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx",
            "txt", "png", "jpg", "jpeg", "zip");

    @Value("${app.upload-dir:uploads}")
    private String uploadDir;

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
                       @RequestParam(defaultValue = "") String content,
                       @RequestParam(required = false) MultipartFile file,
                       HttpSession session) throws IOException {
        User user = currentUser(session);
        if (user == null) return "redirect:/login";
        Gig gig = gigRepository.findById(id).orElse(null);
        User freelancer = userRepository.findById(fid).orElse(null);
        if (gig == null || freelancer == null || !canChat(gig, user, freelancer)) {
            return "redirect:/dashboard";
        }

        String back = "redirect:/gigs/" + id + "/chat/" + fid;
        String text = content.trim();
        boolean hasFile = file != null && !file.isEmpty();
        if (text.length() > 1000 || (text.isEmpty() && !hasFile)) return back;

        ChatMessage m = new ChatMessage();
        m.setGig(gig);
        m.setFreelancer(freelancer);
        m.setSender(user);
        m.setContent(text);

        if (hasFile) {
            String original = Paths.get(file.getOriginalFilename() == null ? "file"
                    : file.getOriginalFilename()).getFileName().toString();
            int dot = original.lastIndexOf('.');
            String ext = dot >= 0 ? original.substring(dot + 1).toLowerCase() : "";
            if (!ALLOWED.contains(ext)) return back + "?error=type";

            String stored = UUID.randomUUID() + "." + ext;
            Path dir = Paths.get(uploadDir).toAbsolutePath();
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(stored));

            m.setAttachmentName(original);
            m.setStoredName(stored);
        }

        messageRepository.save(m);
        return back;
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String tooLarge(HttpServletRequest request) {
        return "redirect:" + request.getRequestURI() + "?error=size";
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
                        m.getMessageId(),
                        m.getSender().getName(),
                        m.getContent(),
                        m.getSentAt().format(f),
                        m.getSender().getUserId().equals(user.getUserId()),
                        m.getAttachmentName()))
                .toList();
    }

    @GetMapping("/gigs/{id}/chat/{fid}/files/{mid}")
    public ResponseEntity<Resource> download(@PathVariable Long id, @PathVariable Long fid,
                                             @PathVariable Long mid, HttpSession session) {
        User user = currentUser(session);
        Gig gig = gigRepository.findById(id).orElse(null);
        User freelancer = userRepository.findById(fid).orElse(null);
        if (user == null || gig == null || freelancer == null || !canChat(gig, user, freelancer)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        ChatMessage m = messageRepository.findById(mid).orElse(null);
        if (m == null || m.getStoredName() == null
                || !m.getGig().getGigId().equals(id)
                || !m.getFreelancer().getUserId().equals(fid)) {
            return ResponseEntity.notFound().build();
        }

        Path file = Paths.get(uploadDir).toAbsolutePath().resolve(m.getStoredName()).normalize();
        if (!Files.exists(file)) return ResponseEntity.notFound().build();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(m.getAttachmentName(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(new FileSystemResource(file));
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