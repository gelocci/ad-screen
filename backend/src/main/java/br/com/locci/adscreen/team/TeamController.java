package br.com.locci.adscreen.team;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.points.service.Money;
import br.com.locci.adscreen.user.entity.Access;
import br.com.locci.adscreen.user.entity.OrganizationUser;
import br.com.locci.adscreen.user.entity.Permission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/** Menu Usuários da organização. Quem confere o que cada um pode mudar é o TeamService. */
@Controller
@RequestMapping("/admin/users")
public class TeamController {

    /** Uma linha da lista. manageable: quem está olhando pode mexer nela. */
    public record Row(UUID id, String name, String email, List<String> can, boolean administrator, boolean self,
                      boolean manageable) {
    }

    public record Waiting(OrganizationInvite invite, List<String> can, boolean administrator, boolean manageable) {
    }

    /** O link que acabou de ser gerado, para copiar ou mandar pelo WhatsApp. */
    public record NewLink(String title, String help, String url, String message) {
    }

    private final TeamService teamService;
    private final AdminContextService context;
    private final InviteMailer mailer;
    private final OrganizationAddress address;
    private final CentralLogin centralLogin;

    public TeamController(TeamService teamService, AdminContextService context, InviteMailer mailer,
                          OrganizationAddress address, CentralLogin centralLogin) {
        this.teamService = teamService;
        this.context = context;
        this.mailer = mailer;
        this.address = address;
        this.centralLogin = centralLogin;
    }

    @GetMapping
    public String list(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        Access own = own(auth, org);
        boolean manages = own.can(Permission.USERS);
        model.addAttribute("canInvite", manages);
        model.addAttribute("people", teamService.members(org.getId()).stream()
                .map(m -> new Row(m.getUser().getId(), m.getUser().getName(), m.getUser().getEmail(), labels(m.access()),
                        m.isAdministrator(), isSelf(auth, m), manages && own.covers(m.access())))
                .sorted(Comparator.comparing(Row::self).reversed().thenComparing(Row::name, String.CASE_INSENSITIVE_ORDER))
                .toList());
        model.addAttribute("waiting", teamService.invites(org.getId()).stream()
                .map(i -> new Waiting(i, labels(i.access()), i.access().administrator(), manages && own.covers(i.access())))
                .toList());
        return "admin/team/list";
    }

    @GetMapping("/new")
    public String inviteForm(Authentication auth, HttpServletRequest request, HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        context.requireAny(auth, org.getId(), Permission.USERS);
        fillChoices(model, own(auth, org));
        model.addAttribute("mailOn", mailer.enabled());
        if (!model.containsAttribute("access")) {
            model.addAttribute("access", new Access(false, Set.of(), null));
        }
        return "admin/team/invite";
    }

    @PostMapping
    public String invite(@RequestParam String name, @RequestParam String email,
                         @RequestParam(defaultValue = "false") boolean administrator,
                         @RequestParam(defaultValue = "") Set<Permission> permissions,
                         @RequestParam(defaultValue = "") String monthlyLimit,
                         Authentication auth, HttpServletRequest request, HttpServletResponse response,
                         Model model, RedirectAttributes flash) {
        Organization org = context.resolveCurrentOrg(auth, request, response);
        try {
            Access access = access(administrator, permissions, monthlyLimit);
            announce(teamService.invite(org.getId(), auth.getName(), name, email, access), flash);
            return "redirect:/admin/users";
        } catch (IllegalArgumentException e) {
            // volta com o que já estava preenchido
            model.addAttribute("error", e.getMessage());
            model.addAttribute("name", name);
            model.addAttribute("email", email);
            model.addAttribute("access", new Access(administrator, permissions, null));
            model.addAttribute("monthlyLimit", monthlyLimit);
            return inviteForm(auth, request, response, model);
        }
    }

    @PostMapping("/invites/{inviteId}/resend")
    public String resend(@PathVariable UUID inviteId, Authentication auth, HttpServletRequest request,
                         HttpServletResponse response, RedirectAttributes flash) {
        Organization org = context.resolveCurrentOrg(auth, request, response);
        announce(teamService.resend(org.getId(), auth.getName(), inviteId), flash);
        return "redirect:/admin/users";
    }

    @PostMapping("/invites/{inviteId}/delete")
    public String cancel(@PathVariable UUID inviteId, Authentication auth, HttpServletRequest request,
                         HttpServletResponse response, RedirectAttributes flash) {
        Organization org = context.resolveCurrentOrg(auth, request, response);
        teamService.cancel(org.getId(), auth.getName(), inviteId);
        flash.addFlashAttribute("success", "Convite cancelado. O link não funciona mais.");
        return "redirect:/admin/users";
    }

    @GetMapping("/{userId}")
    public String edit(@PathVariable UUID userId, Authentication auth, HttpServletRequest request,
                       HttpServletResponse response, Model model) {
        Organization org = context.fillContext(auth, request, response, model);
        OrganizationUser member = teamService.member(org.getId(), userId);
        Access own = own(auth, org);
        boolean self = isSelf(auth, member);
        context.requireAny(auth, org.getId(), Permission.USERS);
        if (!own.covers(member.access())) {
            throw new AccessDeniedException("Só um administrador muda esta pessoa.");
        }
        fillChoices(model, own);
        boolean onlyHere = teamService.belongsOnlyHere(org.getId(), userId);
        model.addAttribute("person", member.getUser());
        model.addAttribute("access", member.access());
        model.addAttribute("monthlyLimit", Money.toInput(member.access().monthlyLimitCents()));
        model.addAttribute("self", self);
        model.addAttribute("canRename", onlyHere);
        model.addAttribute("canChangeAccess", !self || own.administrator());
        // com o login central a senha é trocada lá
        model.addAttribute("canLinkPassword", onlyHere && !centralLogin.enabled());
        return "admin/team/edit";
    }

    @PostMapping("/{userId}")
    public String update(@PathVariable UUID userId, @RequestParam(required = false) String name,
                         @RequestParam(defaultValue = "false") boolean withAccess,
                         @RequestParam(defaultValue = "false") boolean administrator,
                         @RequestParam(defaultValue = "") Set<Permission> permissions,
                         @RequestParam(defaultValue = "") String monthlyLimit,
                         Authentication auth, HttpServletRequest request, HttpServletResponse response,
                         RedirectAttributes flash) {
        Organization org = context.resolveCurrentOrg(auth, request, response);
        try {
            teamService.update(org.getId(), auth.getName(), userId, name,
                    withAccess ? access(administrator, permissions, monthlyLimit) : null);
            flash.addFlashAttribute("success", "Pronto. As mudanças já valem.");
            return "redirect:/admin/users";
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/users/" + userId;
        }
    }

    @PostMapping("/{userId}/delete")
    public String remove(@PathVariable UUID userId, Authentication auth, HttpServletRequest request,
                         HttpServletResponse response, RedirectAttributes flash) {
        Organization org = context.resolveCurrentOrg(auth, request, response);
        String name = teamService.member(org.getId(), userId).getUser().getName();
        try {
            teamService.remove(org.getId(), auth.getName(), userId);
            flash.addFlashAttribute("success", "Pronto. " + name + " não entra mais no painel.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{userId}/password-link")
    public String passwordLink(@PathVariable UUID userId, Authentication auth, HttpServletRequest request,
                               HttpServletResponse response, RedirectAttributes flash) {
        Organization org = context.resolveCurrentOrg(auth, request, response);
        try {
            String token = teamService.passwordLink(org.getId(), auth.getName(), userId);
            flash.addFlashAttribute("newLink", new NewLink("Link de senha pronto",
                    "Mande para a pessoa. Vale por 7 dias e serve uma vez. A senha atual continua até ela criar a nova.",
                    address.main() + "/invite?token=" + token, "Crie a sua senha nova do AdScreen: "));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users/" + userId;
    }

    @ExceptionHandler(NoSuchElementException.class)
    public void notFound(HttpServletResponse response) throws IOException {
        response.sendError(HttpStatus.NOT_FOUND.value());
    }

    private void announce(TeamService.Sent sent, RedirectAttributes flash) {
        OrganizationInvite invite = sent.invite();
        Organization org = invite.getOrganization();
        String url = (address.enabled() ? address.of(org) : address.main()) + "/invite/" + sent.token();
        boolean mailed = mailer.send(invite, url);
        flash.addFlashAttribute("newLink", new NewLink(
                mailed ? "Convite enviado para " + invite.getEmail() : "Convite de " + invite.getName() + " pronto",
                mailed ? "Vale por 7 dias e só serve para este e-mail. Se não chegar, mande o link você mesmo."
                        : "Mande este link para " + invite.getEmail() + ". Vale por 7 dias e só serve para este e-mail.",
                url, org.getName() + " convidou você para o AdScreen: "));
    }

    private Access own(Authentication auth, Organization org) {
        return context.accessIn(auth, org.getId()).orElseThrow();
    }

    private static boolean isSelf(Authentication auth, OrganizationUser member) {
        return member.getUser().getEmail().equals(auth.getName());
    }

    private static void fillChoices(Model model, Access own) {
        model.addAttribute("own", own);
        model.addAttribute("choices", Permission.values());
    }

    private static Access access(boolean administrator, Set<Permission> permissions, String monthlyLimit) {
        boolean buys = !administrator && permissions.contains(Permission.POINTS);
        return new Access(administrator, permissions, buys ? Money.parse(monthlyLimit) : null);
    }

    private static List<String> labels(Access access) {
        if (access.administrator()) return List.of("Administrador");
        if (access.permissions().isEmpty()) return List.of("Só olha");
        return Stream.of(Permission.values()).filter(access::can)
                .map(p -> p == Permission.POINTS && access.monthlyLimitCents() != null
                        ? "Contratar até " + Money.format(access.monthlyLimitCents()) + " por mês" : p.getLabel())
                .toList();
    }
}
