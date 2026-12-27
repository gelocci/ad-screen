package br.com.locci.adscreen.user.service;

import br.com.locci.adscreen.auth.service.RefreshTokenService;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** O que cada pessoa muda na própria conta. */
@Service
@Transactional
public class OwnAccountService {

    private final AppUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenService refreshTokenService;
    private final InviteService inviteService;

    public OwnAccountService(AppUserRepository users, PasswordEncoder passwordEncoder, RefreshTokenService refreshTokenService,
                             InviteService inviteService) {
        this.inviteService = inviteService;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
    }

    public void rename(String email, String name) {
        find(email).rename(name);
    }

    /** Os outros aparelhos saem. Devolve a sessão nova deste. */
    public String changePassword(String email, String current, String next) {
        AppUser user = find(email);
        if (!passwordEncoder.matches(current, user.getPasswordHash())) {
            throw new IllegalArgumentException("A senha atual não confere.");
        }
        user.changePassword(inviteService.encode(next));
        refreshTokenService.revokeAll(user);
        return refreshTokenService.create(find(email)).getToken();
    }

    private AppUser find(String email) {
        return users.findByEmail(email).orElseThrow();
    }
}
