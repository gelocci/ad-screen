package br.com.locci.adscreen.contact.controller;

import br.com.locci.adscreen.contact.entity.ContactMessage;
import br.com.locci.adscreen.contact.repository.ContactMessageRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

/** Lado do AdScreen: ler e marcar o que já foi respondido. O SecurityConfig só deixa entrar o superadmin. */
@Controller
@RequestMapping("/platform/messages")
public class ContactMessagesController {

    public record Row(ContactMessage message, LocalDateTime when) {
        static Row of(ContactMessage m) {
            return new Row(m, LocalDateTime.ofInstant(m.getCreatedAt(), ZoneId.of("America/Sao_Paulo")));
        }
    }

    private final ContactMessageRepository messages;

    public ContactMessagesController(ContactMessageRepository messages) {
        this.messages = messages;
    }

    @GetMapping
    public String page(Model model) {
        List<Row> rows = messages.findTop200ByOrderByAnsweredAscCreatedAtDesc().stream().map(Row::of).toList();
        model.addAttribute("superAdmin", true);
        model.addAttribute("waiting", rows.stream().filter(r -> !r.message().isAnswered()).toList());
        model.addAttribute("answered", rows.stream().filter(r -> r.message().isAnswered()).toList());
        return "admin/messages/list";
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
