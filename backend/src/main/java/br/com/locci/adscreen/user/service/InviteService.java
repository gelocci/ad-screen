package br.com.locci.adscreen.user.service;

import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Link em que a pessoa cria a própria senha. Serve para o primeiro acesso e para quem esqueceu a senha. */
@Service
@Transactional
public class InviteService {

    public static final int MIN_PASSWORD = 8;
    // o BCrypt só considera os primeiros 72 bytes
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final Duration VALIDITY = Duration.ofDays(7);

    private final AppUserRepository appUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;

    public InviteService(
            AppUserRepository appUserRepository,
            PasswordEncoder passwordEncoder,
            RefreshTokenService refreshTokenService
    ) {
        this.appUserRepository = appUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
    }

    /** Um link novo invalida o anterior. A senha atual vale até o link ser usado. */
    public String createFor(UUID userId) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("Usuário não encontrado."));
        if (user.isSuperAdmin()) {
            throw new IllegalArgumentException("A senha de um administrador do AdScreen não é trocada por link.");
        }
        String token = LinkToken.create();
        user.invite(LinkToken.hash(token), Instant.now().plus(VALIDITY));
        return token;
    }

    @Transactional(readOnly = true)
    public Optional<AppUser> find(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return appUserRepository.findByInviteHash(LinkToken.hash(token)).filter(u -> u.isInviteValid(Instant.now()));
    }

    public void accept(String token, String password) {
        AppUser user = find(token)
                .orElseThrow(() -> new IllegalArgumentException("Este link venceu ou já foi usado. Peça outro."));
        user.acceptInvite(encode(password));
        refreshTokenService.revokeAll(user);
    }

    /** Confere e embaralha uma senha nova. */
    public String encode(String password) {
        if (password == null || password.length() < MIN_PASSWORD) {
            throw new IllegalArgumentException("A senha precisa ter pelo menos " + MIN_PASSWORD + " caracteres.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("A senha é longa demais.");
        }
        return passwordEncoder.encode(password);
    }
}
