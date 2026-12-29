package br.com.locci.adscreen.login;

import br.com.locci.adscreen.audit.AuditTrail;
import br.com.locci.adscreen.auth.service.AuthCookies;
import br.com.locci.adscreen.auth.service.JwtService;
import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.service.OrganizationAccessService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** A volta do Gelocci Auth: abre a mesma sessão por cookies que o resto do AdScreen já usa. */
@Component
public class CentralLoginHandler implements AuthenticationSuccessHandler, AuthenticationFailureHandler {

    static final String TARGET = "target";
    private static final Logger log = LoggerFactory.getLogger(CentralLoginHandler.class);

    private final AccountService accountService;
    private final OrganizationAccessService organizationAccessService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuthCookies cookies;
    private final AuditTrail audit;

    public CentralLoginHandler(
            AccountService accountService,
            OrganizationAccessService organizationAccessService,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            AuthCookies cookies,
            AuditTrail audit
    ) {
        this.audit = audit;
        this.accountService = accountService;
        this.organizationAccessService = organizationAccessService;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.cookies = cookies;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        OidcUser person = (OidcUser) authentication.getPrincipal();
        String target = endHandshake(request);
        AppUser user;
        try {
            user = accountService.signIn(person.getSubject(), person.getEmail(),
                    Boolean.TRUE.equals(person.getEmailVerified()), person.getFullName());
        } catch (AccountService.RefusedException e) {
            response.sendRedirect("/login?error=" + e.reason());
            return;
        }
        cookies.addAccess(request, response, jwtService.generateAccessToken(user.getEmail()));
        cookies.addRefresh(request, response, refreshTokenService.create(user).getToken());
        cookies.addIdToken(request, response, person.getIdToken().getTokenValue());
        audit.signedIn(user.getEmail(), request);

        // quem veio de um convite ainda não tem organização: volta para aceitar
        boolean withoutCompany = !target.contains("/invite/") && !user.isSuperAdmin()
                && organizationAccessService.findOrganizationsByUserEmail(user.getEmail()).isEmpty();
        response.sendRedirect(withoutCompany ? "/register" : target);
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        log.warn("O login central falhou: {}", exception.getMessage());
        endHandshake(request);
        response.sendRedirect("/login?error=login");
    }

    /** A sessão do servidor só existe durante a ida e a volta ao Gelocci Auth. */
    private static String endHandshake(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) return "/admin";
        Object target = session.getAttribute(TARGET);
        session.invalidate();
        return target == null ? "/admin" : (String) target;
    }
}
