package br.com.locci.adscreen.mural;

import br.com.locci.adscreen.ad.entity.Ad;
import br.com.locci.adscreen.ad.service.AdService;
import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.mural.MuralService.Post;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

/** Aprovar, recusar e tirar da TV o que chegou pelo celular. */
@Controller
@RequestMapping({"/admin/ads/{id}/posts", "/platform/ads/{id}/posts"})
public class MuralAdminController {

    private final MuralService mural;
    private final AdService adService;
    private final AdminContextService context;

    public MuralAdminController(MuralService mural, AdService adService, AdminContextService context) {
        this.mural = mural;
        this.adService = adService;
        this.context = context;
    }

    @GetMapping
    public String page(@PathVariable UUID id, Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Ad ad = editable(id, auth);
        context.fillContext(auth, request, response, model);
        List<Post> posts = mural.all(id);
        model.addAttribute("ad", ad);
        model.addAttribute("waiting", posts.stream().filter(p -> !p.approved()).toList());
        model.addAttribute("approved", posts.stream().filter(Post::approved).toList());
        return "admin/ads/posts";
    }

    @GetMapping("/{postId}")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id, @PathVariable UUID postId, Authentication auth) {
        editable(id, auth);
        return mural.photo(id, postId, false);
    }

    @PostMapping("/{postId}/approve")
    public String approve(@PathVariable UUID id, @PathVariable UUID postId, Authentication auth, RedirectAttributes flash) {
        editable(id, auth);
        try {
            mural.approve(id, postId);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/ads/" + id + "/posts";
    }

    @PostMapping("/{postId}/remove")
    public String remove(@PathVariable UUID id, @PathVariable UUID postId, Authentication auth) {
        editable(id, auth);
        mural.remove(id, postId);
        return "redirect:/admin/ads/" + id + "/posts";
    }

    private Ad editable(UUID id, Authentication auth) {
        Ad ad = adService.findAd(id);
        context.requireEditor(auth, ad.getOrganization().getId());
        return ad;
    }
}
