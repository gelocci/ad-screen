package br.com.locci.adscreen.team;

import br.com.locci.adscreen.organization.entity.Organization;
import br.com.locci.adscreen.organization.repository.OrganizationRepository;
import br.com.locci.adscreen.user.entity.Access;
import br.com.locci.adscreen.user.entity.AppUser;
import br.com.locci.adscreen.user.entity.OrganizationUser;
import br.com.locci.adscreen.user.entity.OrganizationUserId;
import br.com.locci.adscreen.user.entity.Permission;
import br.com.locci.adscreen.user.repository.AppUserRepository;
import br.com.locci.adscreen.user.repository.OrganizationUserRepository;
import br.com.locci.adscreen.user.service.InviteService;
import br.com.locci.adscreen.user.service.LinkToken;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

/**
 * As pessoas de uma organização: convidar, marcar o que cada uma pode e excluir.
 * actor é o e-mail de quem está mexendo. As mudanças seguram a linha da organização, para ela
 * nunca ficar sem administrador.
 */
@Service
@Transactional
public class TeamService {

    private static final Duration VALIDITY = Duration.ofDays(7);
    /** Quem se cadastra sozinho também convida: sem teto, daria para mandar e-mail à vontade. */
    private static final int MAX_WAITING = 50;

    /** O link só existe agora: depois, só gerando outro. */
    public record Sent(OrganizationInvite invite, String token) {
    }

    private final OrganizationRepository organizationRepository;
    private final OrganizationUserRepository memberRepository;
    private final OrganizationInviteRepository inviteRepository;
    private final AppUserRepository appUserRepository;
    private final InviteService passwordLinks;

    public TeamService(
            OrganizationRepository organizationRepository,
            OrganizationUserRepository memberRepository,
            OrganizationInviteRepository inviteRepository,
            AppUserRepository appUserRepository,
            InviteService passwordLinks
    ) {
        this.organizationRepository = organizationRepository;
        this.memberRepository = memberRepository;
        this.inviteRepository = inviteRepository;
        this.appUserRepository = appUserRepository;
        this.passwordLinks = passwordLinks;
    }

    @Transactional(readOnly = true)
    public List<OrganizationUser> members(UUID organizationId) {
        return memberRepository.findByOrganizationIdFetchUser(organizationId);
    }

    @Transactional(readOnly = true)
    public List<OrganizationInvite> invites(UUID organizationId) {
        return inviteRepository.findByOrganization_IdOrderByName(organizationId);
    }

    @Transactional(readOnly = true)
    public OrganizationUser member(UUID organizationId, UUID userId) {
        return members(organizationId).stream().filter(m -> m.getUser().getId().equals(userId)).findFirst()
                .orElseThrow(() -> new NoSuchElementException("Esta pessoa não é da organização."));
    }

    /** A conta é só desta organização, então o nome e a senha também são assunto dela. */
    @Transactional(readOnly = true)
    public boolean belongsOnlyHere(UUID organizationId, UUID userId) {
        return memberRepository.findUsersOnlyIn(organizationId).contains(userId);
    }

    public Sent invite(UUID organizationId, String actor, String name, String email, Access access) {
        Organization organization = lock(organizationId);
        requireCovers(organizationId, actor, access);
        String cleanEmail = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (cleanEmail.length() > 255 || !cleanEmail.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new IllegalArgumentException("Confira o e-mail.");
        }
        if (members(organizationId).stream().anyMatch(m -> m.getUser().getEmail().equals(cleanEmail))) {
            throw new IllegalArgumentException("Esta pessoa já está na lista. Use o lápis para mudar o que ela pode fazer.");
        }
        if (inviteRepository.existsByOrganization_IdAndEmail(organizationId, cleanEmail)) {
            throw new IllegalArgumentException("Já existe um convite esperando para este e-mail. Envie de novo ou cancele na lista.");
        }
        if (inviteRepository.countByOrganization_Id(organizationId) >= MAX_WAITING) {
            throw new IllegalArgumentException("Já existem " + MAX_WAITING + " convites esperando. Cancele os que não servem mais.");
        }
        refuseSuperAdmin(cleanEmail);
        return send(OrganizationInvite.create(organization, cleanName(name), cleanEmail, access));
    }

    public Sent resend(UUID organizationId, String actor, UUID inviteId) {
        lock(organizationId);
        return send(manageableInvite(organizationId, actor, inviteId));
    }

    public void cancel(UUID organizationId, String actor, UUID inviteId) {
        lock(organizationId);
        inviteRepository.delete(manageableInvite(organizationId, actor, inviteId));
    }

    /** access nulo deixa as permissões como estão. */
    public void update(UUID organizationId, String actor, UUID userId, String name, Access access) {
        lock(organizationId);
        OrganizationUser member = manageableMember(organizationId, actor, userId);
        if (name != null && belongsOnlyHere(organizationId, userId)) {
            member.getUser().rename(cleanName(name));
        }
        if (access == null) return;
        requireCovers(organizationId, actor, access);
        if (member.getUser().getEmail().equals(actor) && !member.isAdministrator() && !access.equals(member.access())) {
            throw new AccessDeniedException("Só um administrador muda o que você pode fazer.");
        }
        if (!access.administrator()) requireAnotherAdministrator(organizationId, member);
        member.grant(access);
    }

    /** Tira a pessoa desta organização. O que ela criou fica. */
    public void remove(UUID organizationId, String actor, UUID userId) {
        lock(organizationId);
        OrganizationUser member = manageableMember(organizationId, actor, userId);
        if (member.getUser().getEmail().equals(actor)) {
            throw new IllegalArgumentException("Você não pode excluir a si mesmo.");
        }
        requireAnotherAdministrator(organizationId, member);
        memberRepository.deleteById(new OrganizationUserId(organizationId, userId));
    }

    /** Para quem esqueceu a senha. Quem também é de outra organização não recebe: o link abriria as duas. */
    public String passwordLink(UUID organizationId, String actor, UUID userId) {
        manageableMember(organizationId, actor, userId);
        if (!belongsOnlyHere(organizationId, userId)) {
            throw new IllegalArgumentException("Esta pessoa também é de outra organização. Fale com o AdScreen para trocar a senha.");
        }
        return passwordLinks.createFor(userId);
    }

    @Transactional(readOnly = true)
    public Optional<OrganizationInvite> findInvite(String token) {
        return inviteRepository.findByTokenHash(LinkToken.hash(token)).filter(i -> !i.isExpired());
    }

    /** A pessoa já tem conta com que entrar; então aceita entrando com ela, sem criar outra senha. */
    @Transactional(readOnly = true)
    public boolean hasAccount(String email) {
        return appUserRepository.findByEmail(email).filter(AppUser::hasAccess).isPresent();
    }

    public OrganizationInvite acceptAs(String token, String email) {
        OrganizationInvite invite = claim(token);
        if (!invite.getEmail().equals(email)) {
            throw new AccessDeniedException("Este convite é de outro e-mail.");
        }
        return join(invite, appUserRepository.findByEmail(email).orElseThrow());
    }

    /** Primeiro acesso: cria a conta e já entra na organização. */
    public OrganizationInvite acceptAsNew(String token, String name, String password) {
        OrganizationInvite invite = claim(token);
        String passwordHash = passwordLinks.encode(password);
        String cleanName = cleanName(name);
        AppUser user = appUserRepository.findByEmail(invite.getEmail()).orElse(null);
        if (user == null) {
            user = appUserRepository.save(AppUser.create(cleanName, invite.getEmail(), passwordHash));
        } else if (user.hasAccess()) {
            throw new IllegalArgumentException("Este e-mail já tem conta. Entre com ela para aceitar.");
        } else {
            user.rename(cleanName);
            user.acceptInvite(passwordHash);
        }
        return join(invite, user);
    }

    private OrganizationInvite claim(String token) {
        OrganizationInvite invite = findInvite(token).orElseThrow(TeamService::gone);
        lock(invite.getOrganization().getId());
        // dois cliques seguidos: o segundo só passa daqui depois do primeiro, e o convite já não existe
        if (!inviteRepository.stillExists(invite.getId())) throw gone();
        return invite;
    }

    private static IllegalArgumentException gone() {
        return new IllegalArgumentException("Este convite venceu ou já foi usado. Peça outro.");
    }

    private OrganizationInvite join(OrganizationInvite invite, AppUser user) {
        refuseSuperAdmin(user.getEmail());
        UUID organizationId = invite.getOrganization().getId();
        if (!memberRepository.existsById(new OrganizationUserId(organizationId, user.getId()))) {
            memberRepository.save(OrganizationUser.join(invite.getOrganization(), user, invite.access()));
        }
        inviteRepository.delete(invite);
        return invite;
    }

    private Sent send(OrganizationInvite invite) {
        String token = LinkToken.create();
        invite.send(LinkToken.hash(token), Instant.now().plus(VALIDITY));
        return new Sent(inviteRepository.save(invite), token);
    }

    private OrganizationInvite manageableInvite(UUID organizationId, String actor, UUID inviteId) {
        OrganizationInvite invite = inviteRepository.findByIdAndOrganization_Id(inviteId, organizationId)
                .orElseThrow(() -> new NoSuchElementException("Este convite não existe mais."));
        requireCovers(organizationId, actor, invite.access());
        return invite;
    }

    private OrganizationUser manageableMember(UUID organizationId, String actor, UUID userId) {
        OrganizationUser member = member(organizationId, userId);
        requireCovers(organizationId, actor, member.access());
        return member;
    }

    private void requireCovers(UUID organizationId, String actor, Access wanted) {
        Access own = members(organizationId).stream().filter(m -> m.getUser().getEmail().equals(actor))
                .map(OrganizationUser::access).findFirst()
                .orElseThrow(() -> new AccessDeniedException("Sem permissão nesta organização."));
        if (!own.can(Permission.USERS)) {
            throw new AccessDeniedException("Você não cuida dos usuários desta organização.");
        }
        if (!own.covers(wanted)) {
            throw new AccessDeniedException("Só dá para mexer no que você também pode fazer.");
        }
    }

    private void requireAnotherAdministrator(UUID organizationId, OrganizationUser member) {
        if (member.isAdministrator() && members(organizationId).stream()
                .noneMatch(m -> m.isAdministrator() && !m.getId().equals(member.getId()))) {
            throw new IllegalArgumentException("A organização precisa de pelo menos um administrador. Escolha outro antes.");
        }
    }

    private void refuseSuperAdmin(String email) {
        if (appUserRepository.findByEmail(email).filter(AppUser::isSuperAdmin).isPresent()) {
            throw new IllegalArgumentException("Este e-mail não pode ser convidado. Use outro.");
        }
    }

    private static String cleanName(String name) {
        String clean = name == null ? "" : name.replaceAll("[\\s\\p{Cntrl}]+", " ").strip();
        if (clean.isEmpty()) throw new IllegalArgumentException("Escreva o nome.");
        if (clean.length() > 100) throw new IllegalArgumentException("O nome é longo demais.");
        return clean;
    }

    private Organization lock(UUID organizationId) {
        return organizationRepository.findForUpdate(organizationId)
                .orElseThrow(() -> new NoSuchElementException("Organização não encontrada."));
    }
}
