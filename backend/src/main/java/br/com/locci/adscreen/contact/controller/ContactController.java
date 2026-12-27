package br.com.locci.adscreen.contact.controller;

import br.com.locci.adscreen.contact.entity.ContactMessage;
import br.com.locci.adscreen.contact.repository.ContactMessageRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Fale conosco: aberto a qualquer pessoa, sem conta. */
@Controller
public class ContactController {

    private final ContactMessageRepository messages;

    public ContactController(ContactMessageRepository messages) {
        this.messages = messages;
    }

    @GetMapping("/contact")
    public String page() {
        return "contact/contact";
    }

    @PostMapping("/contact")
    public String send(@RequestParam(defaultValue = "") String name,
                       @RequestParam(defaultValue = "") String replyTo,
                       @RequestParam(defaultValue = "") String message,
                       @RequestParam(defaultValue = "") String website,
                       Model model) {
        // o campo "website" fica escondido na tela: só robô preenche
        if (website.isBlank()) {
            try {
                messages.save(ContactMessage.create(name, replyTo, message));
            } catch (IllegalArgumentException e) {
                model.addAttribute("error", e.getMessage());
                model.addAttribute("name", name);
                model.addAttribute("replyTo", replyTo);
                model.addAttribute("message", message);
                return "contact/contact";
            }
        }
        return "redirect:/contact?sent";
    }
}
