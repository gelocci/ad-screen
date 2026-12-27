package br.com.locci.adscreen.auth.controller;

import org.springframework.web.server.ResponseStatusException;
import br.com.locci.adscreen.auth.dto.LoginRequest;
import br.com.locci.adscreen.auth.dto.LoginResponse;
import br.com.locci.adscreen.auth.entity.RefreshToken;
import br.com.locci.adscreen.auth.service.AuthCookies;
import br.com.locci.adscreen.auth.service.JwtService;
import br.com.locci.adscreen.auth.service.RefreshTokenService;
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

    public AuthController(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            AuthCookies cookies
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.cookies = cookies;
    }

    @PostMapping("/login")
    public LoginResponse login(
            @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse response
    ) {
        AppUser user = appUserRepository.findByEmail(request.email())
                .filter(AppUser::getActive)
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciais inválidas."));

        String accessToken = jwtService.generateAccessToken(user.getEmail());
        RefreshToken refreshToken = refreshTokenService.create(user);

        cookies.addAccess(httpRequest, response, accessToken);
        cookies.addRefresh(httpRequest, response, refreshToken.getToken());

        return new LoginResponse(user.getEmail(), user.getName(), user.isSuperAdmin() ? "SUPERADMIN" : null);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        String token = cookies.read(request, AuthCookies.REFRESH);
        if (token != null) {
            refreshTokenService.revoke(token);
        }
        cookies.clear(request, response);
    }
}
