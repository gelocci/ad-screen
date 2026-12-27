package br.com.locci.adscreen.user.repository;

import br.com.locci.adscreen.user.entity.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AppUserRepository extends JpaRepository<AppUser, UUID> {

    Optional<AppUser> findByEmail(String email);

    Optional<AppUser> findByLoginId(String loginId);

    Optional<AppUser> findByInviteHash(String inviteHash);

    boolean existsByEmail(String email);

    long countBy();
}
