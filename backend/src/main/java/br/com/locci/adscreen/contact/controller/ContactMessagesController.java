package br.com.locci.adscreen.contact.controller;

import br.com.locci.adscreen.contact.entity.ContactMessage;
import br.com.locci.adscreen.contact.repository.ContactMessageRepository;
import br.com.locci.adscreen.contact.repository.ContactPhotoRepository;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Lado do AdScreen: ler e marcar o que já foi respondido. O SecurityConfig só deixa entrar o superadmin. */
@Controller
@RequestMapping("/platform/messages")
public class ContactMessagesController {

    public record Row(ContactMessage message, LocalDateTime when, List<UUID> photos) {
        static Row of(ContactMessage m, List<UUID> photos) {
            return new Row(m, LocalDateTime.ofInstant(m.getCreatedAt(), ZoneId.of("America/Sao_Paulo")), photos);
        }
    }

    private final ContactMessageRepository messages;
    private final ContactPhotoRepository photos;

    public ContactMessagesController(ContactMessageRepository messages, ContactPhotoRepository photos) {
        this.messages = messages;
        this.photos = photos;
    }

    @GetMapping
    public String page(Model model) {
        List<ContactMessage> latest = messages.findTop200ByOrderByAnsweredAscCreatedAtDesc();
        Map<UUID, List<UUID>> sent = photos.findByMessageIdInOrderByPosition(latest.stream().map(ContactMessage::getId).toList())
                .stream().collect(Collectors.groupingBy(ContactPhotoRepository.Ref::getMessageId,
                        Collectors.mapping(ContactPhotoRepository.Ref::getId, Collectors.toList())));
        List<Row> rows = latest.stream().map(m -> Row.of(m, sent.getOrDefault(m.getId(), List.of()))).toList();
        model.addAttribute("superAdmin", true);
        model.addAttribute("waiting", rows.stream().filter(r -> !r.message().isAnswered()).toList());
        model.addAttribute("answered", rows.stream().filter(r -> r.message().isAnswered()).toList());
        return "admin/messages/list";
    }

    @GetMapping("/photos/{id}")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id) {
        return photos.findById(id).map(photo -> ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(photo.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePrivate())
                .body(photo.getData())).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}")
    public String answered(@PathVariable UUID id, @RequestParam boolean answered) {
        messages.findById(id).ifPresent(message -> {
            message.setAnswered(answered);
            messages.save(message);
        });
        return "redirect:/platform/messages";
    }
}
