package br.com.locci.adscreen.login;

import br.com.locci.adscreen.auth.service.AuthCookies;
import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.auth.service.SessionStarter;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
public class LoginController {

    private final CentralLogin centralLogin;
    private final RefreshTokenService refreshTokenService;
    private final AuthCookies cookies;
    private final OrganizationAddress address;
    private final SessionStarter session;

    public LoginController(CentralLogin centralLogin, RefreshTokenService refreshTokenService, AuthCookies cookies,
                           OrganizationAddress address, SessionStarter session) {
        this.session = session;
        this.address = address;
        this.centralLogin = centralLogin;
        this.refreshTokenService = refreshTokenService;
        this.cookies = cookies;
    }

    @GetMapping("/login")
    public String page(@RequestParam(required = false) String redirect, @RequestParam(required = false) String error,
                       Authentication person, Model model,
                       HttpServletRequest request, HttpServletResponse response) {
        String target = address.safeTarget(redirect, "/admin");
        model.addAttribute("target", target);
        if (person == null && centralLogin.enabled() && error == null) {
            return "redirect:" + UriComponentsBuilder.fromPath("/login/start").queryParam("redirect", "{r}")
                    .encode().buildAndExpand(target).toUriString();
        }
        if (person == null) return "login";
        if (address.enabled()) session.share(person.getName(), request, response);
        return "redirect:" + target;
    }

    /** Entrada de quem administra o AdScreen. Quem está com conta de cliente pode trocar de conta aqui. */
    @GetMapping("/platform/login")
    public String platform(@RequestParam(required = false) String redirect, Authentication person, Model model) {
        boolean alreadyIn = person != null && person.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPERADMIN".equals(a.getAuthority()));
        if (alreadyIn) return "redirect:" + address.safeTarget(redirect, "/platform");
        if (centralLogin.enabled()) return "redirect:/login/start?redirect=/platform";
        model.addAttribute("platform", true);
        model.addAttribute("target", address.safeTarget(redirect, "/platform"));
        return "login";
    }

    /** Vai ao Gelocci Auth. "new" abre a tela de criar conta; "password", a de trocar a senha; "email" já vem escrito nela. */
    @GetMapping("/login/start")
    public String start(@RequestParam(required = false) String redirect,
                        @RequestParam(name = "new", required = false) String createAccount,
                        @RequestParam(required = false) String email,
                        @RequestParam(required = false) String password,
                        HttpServletRequest request) {
        if (!centralLogin.enabled()) {
            return "redirect:/login";
        }
        request.getSession().setAttribute(CentralLoginHandler.TARGET, address.safeTarget(redirect, "/admin"));
        var start = UriComponentsBuilder.fromPath("/oauth2/authorization/" + CentralLoginConfig.REGISTRATION);
        if (createAccount != null) start.queryParam("new", "1");
        if (password != null) start.queryParam("password", "1");
        if (email == null) return "redirect:" + start.toUriString();
        return "redirect:" + start.queryParam("email", "{e}").encode().buildAndExpand(email).toUriString();
    }

    /** login: a pessoa quer entrar com outra conta, e não só sair. */
    @PostMapping("/logout")
    public String leave(@RequestParam(defaultValue = "false") boolean login, HttpServletRequest request, HttpServletResponse response) {
        String session = cookies.read(request, AuthCookies.REFRESH);
        String idToken = cookies.read(request, AuthCookies.ID_TOKEN);
        if (session != null) {
            refreshTokenService.revoke(session);
        }
        cookies.clear(request, response);
        if (login && !centralLogin.enabled()) return "redirect:" + address.main() + "/login";
        String home = address.main() + (login ? "/login" : "/");
        return "redirect:" + (centralLogin.enabled() ? centralLogin.logoutUrl(home, idToken) : address.enabled() ? home : "/");
    }
}
