package br.com.locci.adscreen.support.controller;

import br.com.locci.adscreen.support.service.SupportService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.ZoneId;
import java.util.UUID;

/** Atendimento do lado do AdScreen. O SecurityConfig só deixa entrar o superadmin. */
@Controller
@RequestMapping("/admin/support")
public class SupportInboxController {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    private final SupportService service;

    public SupportInboxController(SupportService service) {
        this.service = service;
    }

    @ModelAttribute("zone")
    public ZoneId zone() {
        return ZONE;
    }

    @GetMapping
    public String list(Model model) {
        model.addAttribute("superAdmin", true);
        model.addAttribute("waiting", service.waiting());
        model.addAttribute("others", service.others());
        return "admin/support/list";
    }

    @GetMapping("/{id}")
    public String conversation(@PathVariable UUID id, Model model) {
        SupportService.View view = service.forTeam(id);
        model.addAttribute("superAdmin", true);
        model.addAttribute("conversation", view.conversation());
        model.addAttribute("messages", view.messages());
        return "admin/support/conversation";
    }

    @PostMapping("/{id}")
    public String reply(@PathVariable UUID id, @RequestParam String text, RedirectAttributes flash) {
        try {
            service.reply(id, text);
            flash.addFlashAttribute("success", "Resposta enviada. Ela aparece na conversa do visitante.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/support/" + id;
    }

    @PostMapping("/{id}/close")
    public String close(@PathVariable UUID id, RedirectAttributes flash) {
        service.close(id);
        flash.addFlashAttribute("success", "Conversa encerrada. Se o visitante escrever de novo, ela volta para a fila.");
        return "redirect:/admin/support";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable UUID id, RedirectAttributes flash) {
        service.delete(id);
        flash.addFlashAttribute("success", "Conversa apagada.");
        return "redirect:/admin/support";
    }
}
