package br.com.locci.adscreen.auth.filter;

import br.com.locci.adscreen.auth.service.AuthCookies;
import br.com.locci.adscreen.auth.service.JwtService;
import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.organization.address.OrganizationAddress;
import br.com.locci.adscreen.user.service.DatabaseUserDetailsService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collection;
import java.util.List;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final DatabaseUserDetailsService userDetailsService;
    private final RefreshTokenService refreshTokenService;
    private final AuthCookies cookies;

    public JwtAuthFilter(
            JwtService jwtService,
            DatabaseUserDetailsService userDetailsService,
            RefreshTokenService refreshTokenService,
            AuthCookies cookies
    ) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.refreshTokenService = refreshTokenService;
        this.cookies = cookies;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        String token = cookies.read(request, AuthCookies.ACCESS);
        boolean renew = token == null || !jwtService.isValid(token);
        String email = renew ? emailFromRefreshToken(request) : jwtService.extractSubject(token);

        if (email != null) {
            try {
                if (SecurityContextHolder.getContext().getAuthentication() == null) {
                    UserDetails userDetails = userDetailsService.loadUserByUsername(email);
                    if (!userDetails.isEnabled()) {
                        throw new UsernameNotFoundException("Usuário desativado.");
                    }

                    UsernamePasswordAuthenticationToken auth =
                            new UsernamePasswordAuthenticationToken(
                                    userDetails,
                                    null,
                                    authoritiesHere(userDetails)
                            );

                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                    if (renew) {
                        cookies.addAccess(request, response, jwtService.generateAccessToken(email));
                    }
                }
            } catch (UsernameNotFoundException e) {
                // token válido mas usuário não existe mais no banco ou foi desativado
                // limpa o cookie inválido
                cookies.clear(request, response);
            }
        }

        filterChain.doFilter(request, response);
    }

    /** No endereço de uma organização, quem administra o AdScreen é uma pessoa dela como as outras. */
    private static Collection<? extends GrantedAuthority> authoritiesHere(UserDetails person) {
        return OrganizationAddress.currentId().isPresent()
                ? List.of(new SimpleGrantedAuthority("ROLE_USER")) : person.getAuthorities();
    }

    /** O acesso vence em minutos; enquanto a sessão valer, ele é renovado sem a pessoa perceber. */
    private String emailFromRefreshToken(HttpServletRequest request) {
        String token = cookies.read(request, AuthCookies.REFRESH);
        return token == null ? null : refreshTokenService.findValidEmail(token).orElse(null);
    }
}
