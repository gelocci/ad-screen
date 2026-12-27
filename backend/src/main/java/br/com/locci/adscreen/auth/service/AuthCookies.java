package br.com.locci.adscreen.auth.service;

import br.com.locci.adscreen.organization.address.OrganizationAddress;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Cookies da sessão. Em https saem com Secure, para nunca viajarem sem criptografia.
 * Com endereço por organização eles valem no domínio inteiro, para a pessoa entrar uma vez só.
 */
@Component
public class AuthCookies {

    public static final String ACCESS = "access_token";
    public static final String REFRESH = "refresh_token";
    /** Só para encerrar a conta no Gelocci Auth sem a pergunta "deseja sair?". */
    public static final String ID_TOKEN = "id_token";

    private final int accessMaxAge;
    private final int refreshMaxAge;
    private final OrganizationAddress address;

    public AuthCookies(
            @Value("${app.jwt.access-token-expiration}") int accessMaxAge,
            @Value("${app.jwt.refresh-token-expiration}") int refreshMaxAge,
            OrganizationAddress address
    ) {
        this.address = address;
        this.accessMaxAge = accessMaxAge;
        this.refreshMaxAge = refreshMaxAge;
    }

    public void addAccess(HttpServletRequest request, HttpServletResponse response, String token) {
        add(request, response, ACCESS, token, accessMaxAge);
    }

    public void addRefresh(HttpServletRequest request, HttpServletResponse response, String token) {
        add(request, response, REFRESH, token, refreshMaxAge);
    }

    public void addIdToken(HttpServletRequest request, HttpServletResponse response, String token) {
        add(request, response, ID_TOKEN, token, refreshMaxAge);
    }

    public void clear(HttpServletRequest request, HttpServletResponse response) {
        add(request, response, ACCESS, "", 0);
        add(request, response, REFRESH, "", 0);
        add(request, response, ID_TOKEN, "", 0);
    }

    public String read(HttpServletRequest request, String name) {
        if (request.getCookies() == null) return null;
        return Arrays.stream(request.getCookies())
                .filter(c -> name.equals(c.getName()))
                .map(Cookie::getValue)
                .findFirst()
                .orElse(null);
    }

    private void add(HttpServletRequest request, HttpServletResponse response, String name, String value, int maxAge) {
        String domain = address.cookieDomain(request);
        if (domain != null) {
            // tira o de antes dos endereços por organização, que valia só no principal e ficaria no lugar deste
            write(request, response, name, "", 0, null);
        }
        write(request, response, name, value, maxAge, domain);
    }

    private static void write(HttpServletRequest request, HttpServletResponse response, String name, String value,
                              int maxAge, String domain) {
        Cookie cookie = new Cookie(name, value);
        cookie.setHttpOnly(true);
        cookie.setSecure(request.isSecure());
        cookie.setAttribute("SameSite", "Lax");
        cookie.setPath("/");
        if (domain != null) cookie.setDomain(domain);
        cookie.setMaxAge(maxAge);
        response.addCookie(cookie);
    }
}
