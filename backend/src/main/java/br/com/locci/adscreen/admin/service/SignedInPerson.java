package br.com.locci.adscreen.admin.service;

import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Quem está usando o painel, para o pé do menu. */
@Component("signedInPerson")
public class SignedInPerson {

    private final AppUserRepository users;

    public SignedInPerson(AppUserRepository users) {
        this.users = users;
    }

    public String getEmail() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    public String getName() {
        return users.findByEmail(getEmail()).map(AppUser::getName).orElse(getEmail());
    }
}
