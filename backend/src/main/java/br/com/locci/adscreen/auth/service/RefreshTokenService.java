package br.com.locci.adscreen.auth.service;

import br.com.locci.adscreen.auth.entity.RefreshToken;
import br.com.locci.adscreen.auth.repository.RefreshTokenRepository;
import br.com.locci.adscreen.user.entity.AppUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

@Service
@Transactional
public class RefreshTokenService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final long refreshTokenExpiration;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            @Value("${app.jwt.refresh-token-expiration}") long refreshTokenExpiration
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshTokenExpiration = refreshTokenExpiration;
    }

    /** Cada aparelho tem a sua sessão: entrar no celular não derruba o computador. */
    public RefreshToken create(AppUser user) {
        String token = generateToken();
        Instant expiresAt = Instant.now().plusSeconds(refreshTokenExpiration);

        RefreshToken refreshToken = RefreshToken.create(user, token, expiresAt);
        return refreshTokenRepository.save(refreshToken);
    }

    /** E-mail de quem tem esta sessão, se ela ainda vale. */
    @Transactional(readOnly = true)
    public Optional<String> findValidEmail(String token) {
        return refreshTokenRepository.findByToken(token)
                .filter(RefreshToken::isValid)
                .map(t -> t.getUser().getEmail());
    }

    public void revoke(String token) {
        refreshTokenRepository.findByToken(token).ifPresent(RefreshToken::revoke);
    }

    public void revokeAll(AppUser user) {
        refreshTokenRepository.revokeAllByUserId(user.getId());
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
