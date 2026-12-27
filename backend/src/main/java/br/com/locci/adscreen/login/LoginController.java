package br.com.locci.adscreen.login;

import br.com.locci.adscreen.auth.service.AuthCookies;
import br.com.locci.adscreen.auth.service.RefreshTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
public class LoginController {

    private final CentralLogin centralLogin;
    private final RefreshTokenService refreshTokenService;
    private final AuthCookies cookies;

    public LoginController(CentralLogin centralLogin, RefreshTokenService refreshTokenService, AuthCookies cookies) {
        this.centralLogin = centralLogin;
        this.refreshTokenService = refreshTokenService;
        this.cookies = cookies;
    }

    @GetMapping("/login")
    public String page(@RequestParam(required = false) String redirect, Authentication person) {
        return person == null ? "login" : "redirect:" + localOrAdmin(redirect);
    }

    /** Vai ao Gelocci Auth. "new" abre a tela de criar conta; "email" já vem escrito nela. */
    @GetMapping("/login/start")
    public String start(@RequestParam(required = false) String redirect,
                        @RequestParam(name = "new", required = false) String createAccount,
                        @RequestParam(required = false) String email,
                        HttpServletRequest request) {
        if (!centralLogin.enabled()) {
            return "redirect:/login";
        }
        request.getSession().setAttribute(CentralLoginHandler.TARGET, localOrAdmin(redirect));
        var start = UriComponentsBuilder.fromPath("/oauth2/authorization/" + CentralLoginConfig.REGISTRATION);
        if (createAccount != null) start.queryParam("new", "1");
        if (email == null) return "redirect:" + start.toUriString();
        return "redirect:" + start.queryParam("email", "{e}").encode().buildAndExpand(email).toUriString();
    }

    @PostMapping("/logout")
    public String leave(HttpServletRequest request, HttpServletResponse response) {
        String session = cookies.read(request, AuthCookies.REFRESH);
        String idToken = cookies.read(request, AuthCookies.ID_TOKEN);
        if (session != null) {
            refreshTokenService.revoke(session);
        }
        cookies.clear(request, response);
        String home = ServletUriComponentsBuilder.fromCurrentContextPath().path("/").toUriString();
        return "redirect:" + (centralLogin.enabled() ? centralLogin.logoutUrl(home, idToken) : "/");
    }

    /** Só páginas deste site: "//outro.com" e "/\outro.com" o navegador trata como endereço externo. */
    private static String localOrAdmin(String path) {
        boolean local = path != null && path.startsWith("/") && !path.startsWith("//")
                && path.chars().noneMatch(c -> c == '\\' || c < ' ');
        return local ? path : "/admin";
    }
}
