package br.com.locci.adscreen.contact.controller;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.contact.service.AdRequestService;
import br.com.locci.adscreen.organization.service.OrganizationService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** "Deixe que a nossa equipe cria pra você", na tela de anúncio novo. */
@Controller
public class AdRequestController {

    private final AdRequestService requests;
    private final AdminContextService context;
    private final OrganizationService organizations;

    public AdRequestController(AdRequestService requests, AdminContextService context, OrganizationService organizations) {
        this.requests = requests;
        this.context = context;
        this.organizations = organizations;
    }

    @PostMapping("/admin/ads/request")
    public String send(@RequestParam UUID organizationId,
                       @RequestParam(defaultValue = "false") boolean standing,
                       @RequestParam(defaultValue = "") String idea,
                       @RequestParam(required = false) List<MultipartFile> photos,
                       Authentication auth,
                       RedirectAttributes flash) throws IOException {
        context.requireEditor(auth, organizationId);
        List<byte[]> files = new ArrayList<>();
        for (MultipartFile photo : photos == null ? List.<MultipartFile>of() : photos) {
            if (!photo.isEmpty()) files.add(photo.getBytes()); // sem foto, o navegador manda um arquivo vazio
        }
        try {
            requests.send(organizations.findById(organizationId).getName(), auth.getName(), standing, idea, files);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            flash.addFlashAttribute("idea", idea);
            flash.addFlashAttribute("requestStanding", standing);
            return "redirect:/admin/ads/new#pedir";
        }
        flash.addFlashAttribute("success", "Pedido enviado. O orçamento chega em " + auth.getName() + ".");
        return "redirect:/admin/ads";
    }
}
