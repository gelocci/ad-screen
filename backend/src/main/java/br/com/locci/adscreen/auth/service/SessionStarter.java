package br.com.locci.adscreen.auth.service;

import br.com.locci.adscreen.audit.AuditTrail;
import br.com.locci.adscreen.user.service.AppUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

/** Deixa a pessoa dentro do painel logo depois de criar a senha, sem passar pela tela de entrar. */
@Component
public class SessionStarter {

    private final AppUserService appUserService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuthCookies cookies;
    private final AuditTrail audit;

    public SessionStarter(AppUserService appUserService, JwtService jwtService,
                          RefreshTokenService refreshTokenService, AuthCookies cookies, AuditTrail audit) {
        this.audit = audit;
        this.appUserService = appUserService;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.cookies = cookies;
    }

    public void start(String email, HttpServletRequest request, HttpServletResponse response) {
        cookies.addAccess(request, response, jwtService.generateAccessToken(email));
        cookies.addRefresh(request, response, refreshTokenService.create(appUserService.findByEmail(email)).getToken());
        audit.signedIn(email, request);
    }

    /**
     * Regrava a sessão de quem já entrou, para valer também nos endereços das organizações. Quem entrou antes de
     * eles existirem tem o cookie só do principal: o da organização mandaria entrar, e este mandaria de volta, sem fim.
     */
    public void share(String email, HttpServletRequest request, HttpServletResponse response) {
        cookies.addAccess(request, response, jwtService.generateAccessToken(email));
        String refresh = cookies.read(request, AuthCookies.REFRESH);
        if (refresh != null) cookies.addRefresh(request, response, refresh);
        String idToken = cookies.read(request, AuthCookies.ID_TOKEN);
        if (idToken != null) cookies.addIdToken(request, response, idToken);
    }
}
