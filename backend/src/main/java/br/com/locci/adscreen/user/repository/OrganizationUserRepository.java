package br.com.locci.adscreen.user.repository;

import br.com.locci.adscreen.user.entity.OrganizationUser;
import br.com.locci.adscreen.user.entity.OrganizationUserId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface OrganizationUserRepository extends JpaRepository<OrganizationUser, OrganizationUserId> {

    List<OrganizationUser> findByIdUserId(UUID userId);

    List<OrganizationUser> findByIdOrganizationId(UUID organizationId);

    long countByIdOrganizationId(UUID organizationId);

    @Query("select ou from OrganizationUser ou join fetch ou.organization o order by o.name")
    List<OrganizationUser> findAllFetchOrganization();

    /** Contas que só existem neste estabelecimento. Quem administra o AdScreen fica de fora. */
    @Query("""
        select ou.id.userId
        from OrganizationUser ou
        where ou.id.organizationId = :organizationId and ou.user.globalRole is null
          and not exists (select other.id.userId from OrganizationUser other
                          where other.id.userId = ou.id.userId and other.id.organizationId <> :organizationId)
    """)
    List<UUID> findUsersOnlyIn(UUID organizationId);

    @Query("""
        select ou
        from OrganizationUser ou
        join fetch ou.organization o
        join fetch ou.user u
        where u.email = :email
    """)
    List<OrganizationUser> findByUserEmailFetchOrganization(String email);

    @Query("""
        select ou
        from OrganizationUser ou
        join fetch ou.user u
        where ou.id.organizationId = :organizationId
    """)
    List<OrganizationUser> findByOrganizationIdFetchUser(UUID organizationId);
}
