package br.com.locci.adscreen.auth.controller;

import br.com.locci.adscreen.audit.AuditTrail;
import org.springframework.web.server.ResponseStatusException;
import br.com.locci.adscreen.auth.dto.LoginRequest;
import br.com.locci.adscreen.auth.dto.LoginResponse;
import br.com.locci.adscreen.auth.entity.RefreshToken;
import br.com.locci.adscreen.auth.service.AuthCookies;
import br.com.locci.adscreen.auth.service.JwtService;
import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.login.CentralLogin;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AuthCookies cookies;
    private final CentralLogin centralLogin;
    private final AuditTrail audit;

    public AuthController(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            AuthCookies cookies,
            CentralLogin centralLogin,
            AuditTrail audit
    ) {
        this.audit = audit;
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.cookies = cookies;
        this.centralLogin = centralLogin;
    }

    @PostMapping("/login")
    public LoginResponse login(
            @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response
    ) {
        if (centralLogin.enabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        AppUser user = appUserRepository.findByEmail(request.email())
                .filter(AppUser::getActive)
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciais inválidas."));

        String accessToken = jwtService.generateAccessToken(user.getEmail());
        RefreshToken refreshToken = refreshTokenService.create(user);

        cookies.addAccess(httpRequest, response, accessToken);
        cookies.addRefresh(httpRequest, response, refreshToken.getToken());

        audit.signedIn(user.getEmail(), httpRequest);

        return new LoginResponse(user.getEmail(), user.getName(), user.isSuperAdmin() ? "SUPERADMIN" : null);
    }
}
