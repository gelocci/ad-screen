package br.com.locci.adscreen.auth.service;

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

    public SessionStarter(AppUserService appUserService, JwtService jwtService,
                          RefreshTokenService refreshTokenService, AuthCookies cookies) {
        this.appUserService = appUserService;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.cookies = cookies;
    }

    public void start(String email, HttpServletRequest request, HttpServletResponse response) {
        cookies.addAccess(request, response, jwtService.generateAccessToken(email));
        cookies.addRefresh(request, response, refreshTokenService.create(appUserService.findByEmail(email)).getToken());
    }
}
