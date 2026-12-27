package br.com.locci.adscreen.team;

import br.com.locci.adscreen.admin.service.AdminContextService;
import br.com.locci.adscreen.auth.service.AuthCookies;
import br.com.locci.adscreen.auth.service.JwtService;
import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.user.entity.Access;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.user.service.AppUserService;
import br.com.locci.adscreen.user.service.InviteService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** A página que a pessoa convidada abre. Quem não tem conta cria aqui; quem tem entra com ela e aceita. */
@Controller
@RequestMapping("/invite/{token}")
public class JoinController {

    private final TeamService teamService;
    private final AppUserService appUserService;
    private final AdminContextService context;
    private final OrganizationAddress address;
    private final CentralLogin centralLogin;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuthCookies cookies;

    public JoinController(TeamService teamService, AppUserService appUserService, AdminContextService context,
                          OrganizationAddress address, CentralLogin centralLogin, JwtService jwtService,
                          RefreshTokenService refreshTokenService, AuthCookies cookies) {
        this.teamService = teamService;
        this.appUserService = appUserService;
        this.context = context;
        this.address = address;
        this.centralLogin = centralLogin;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.cookies = cookies;
    }

    @GetMapping
    public String page(@PathVariable String token, Authentication auth, HttpServletResponse response, Model model) {
        // o segredo está no endereço: não deixa que ele vá para outros sites
        response.setHeader("Referrer-Policy", "no-referrer");
        Optional<OrganizationInvite> found = find(token);
        if (found.isEmpty()) {
            model.addAttribute("step", "gone");
            return "onboarding/join";
        }
        OrganizationInvite invite = found.get();
        model.addAttribute("invite", invite);
        model.addAttribute("token", token);
        model.addAttribute("minPassword", InviteService.MIN_PASSWORD);
        model.addAttribute("tasks", tasks(invite.access()));
        boolean needsLogin = centralLogin.enabled() || teamService.hasAccount(invite.getEmail());
        if (auth != null && auth.getName().equals(invite.getEmail())) {
            model.addAttribute("step", "accept");
        } else if (auth != null && needsLogin) {
            model.addAttribute("step", "otherAccount");
            model.addAttribute("signedIn", auth.getName());
        } else if (needsLogin) {
            model.addAttribute("step", "login");
            model.addAttribute("loginUrl", loginUrl(invite, token));
        } else {
            model.addAttribute("step", "create");
        }
        return "onboarding/join";
    }

    /** Sem senha é quem já entrou com a conta convidada; com senha é o primeiro acesso. */
    @PostMapping
    public String accept(@PathVariable String token, @RequestParam(required = false) String name,
                         @RequestParam(required = false) String password, Authentication auth,
                         HttpServletRequest request, HttpServletResponse response, Model model) {
        try {
            if (find(token).isEmpty()) return page(token, auth, response, model);
            OrganizationInvite invite;
            if (password == null) {
                if (auth == null) return page(token, null, response, model);
                invite = teamService.acceptAs(token, auth.getName());
            } else {
                if (centralLogin.enabled()) return page(token, auth, response, model);
                invite = teamService.acceptAsNew(token, name, password);
                cookies.addAccess(request, response, jwtService.generateAccessToken(invite.getEmail()));
                cookies.addRefresh(request, response,
                        refreshTokenService.create(appUserService.findByEmail(invite.getEmail())).getToken());
            }
            Organization organization = invite.getOrganization();
            if (address.enabled()) return "redirect:" + address.of(organization) + "/";
            context.setCurrentOrgId(response, organization.getId());
            return "redirect:/admin";
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("name", name);
            return page(token, auth, response, model);
        }
    }

    /** No endereço de uma organização só valem os convites dela. */
    private Optional<OrganizationInvite> find(String token) {
        return teamService.findInvite(token)
                .filter(i -> OrganizationAddress.currentId().map(i.getOrganization().getId()::equals).orElse(true));
    }

    private String loginUrl(OrganizationInvite invite, String token) {
        String back = address.enabled() ? address.of(invite.getOrganization()) + "/invite/" + token : "/invite/" + token;
        var url = UriComponentsBuilder.fromUriString(address.main() + (centralLogin.enabled() ? "/login/start" : "/login"))
                .queryParam("redirect", "{back}");
        if (!centralLogin.enabled()) return url.encode().buildAndExpand(back).toUriString();
        if (!teamService.hasAccount(invite.getEmail())) url.queryParam("new", 1);
        return url.queryParam("email", "{email}").encode().buildAndExpand(back, invite.getEmail()).toUriString();
    }

    private static String tasks(Access access) {
        if (access.administrator()) return "Você vai ser administrador: pode tudo no painel.";
        if (access.permissions().isEmpty()) return "Você vai acompanhar as TVs e os anúncios.";
        return "Você vai cuidar de: " + Stream.of(Permission.values()).filter(access::can)
                .map(p -> p.getLabel().equals("TVs") ? "TVs" : p.getLabel().toLowerCase())
                .collect(Collectors.joining(", ")) + ".";
    }
}
