package com.gpm.project.repository;

import com.gpm.project.domain.ContactSociete;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the ContactSociete entity.
 */
@SuppressWarnings("unused")
@Repository
public interface ContactSocieteRepository extends JpaRepository<ContactSociete, Long> {
    List<ContactSociete> findAllBySocieteIdOrderByIdDesc(Long societeId);
    List<ContactSociete> findBySocieteIdAndMatriculeIn(Long societeId, List<String> matricules);

    List<ContactSociete> findByIdInAndSocieteId(List<Long> ids, Long societeId);

    @Query("select c from ContactSociete c where c.matricule is not null and lower(trim(c.matricule)) = lower(trim(:matricule))")
    List<ContactSociete> findByMatriculeNormalized(@Param("matricule") String matricule);

    @Query(
        "select c from ContactSociete c where " +
        "(:societeId is null or c.societeId = :societeId) and " +
        "(" +
        "  (:nomPrenom is null and :matricule is null) or " +
        "  (:nomPrenom is not null and lower(c.nomPrenom) like lower(concat('%', :nomPrenom, '%'))) or " +
        "  (:matricule is not null and lower(c.matricule) like lower(concat('%', :matricule, '%')))" +
        ")"
    )
    List<ContactSociete> search(
        @Param("societeId") Long societeId,
        @Param("nomPrenom") String nomPrenom,
        @Param("matricule") String matricule
    );

    @Query(
        "select c from ContactSociete c where c.societeId = :societeId " +
            "and (:term = '' " +
            "     or lower(c.nomPrenom) like lower(concat('%', :term, '%')) " +
            "     or lower(c.matricule) like lower(concat('%', :term, '%'))) " +
            "and (:filterAgence = false or c.agenceId in :agenceIds) " +
            "and (:filterRole = false or exists (" +
            "     select u.id from UserAuthSociete u " +
            "     where u.contactSocieteId = c.id " +
            "       and u.societeId = c.societeId " +
            "       and u.roleContactSocieteId in :roleIds)) " +
            "order by c.id desc"
    )
    List<ContactSociete> searchAdvanced(
        @Param("societeId") Long societeId,
        @Param("term") String term,
        @Param("filterRole") boolean filterRole,
        @Param("roleIds") List<Long> roleIds,
        @Param("filterAgence") boolean filterAgence,
        @Param("agenceIds") List<Long> agenceIds
    );

    @Query(
        "select distinct c from ContactSociete c " +
        "join UserAuthSociete u on u.contactSocieteId = c.id and u.societeId = c.societeId " +
        "join RoleContactSociete r on r.id = u.roleContactSocieteId " +
        "where r.code in :roleCodes and c.societeId in :societeIds"
    )
    List<ContactSociete> findAllByRoleCodesAndSocieteIdIn(
        @Param("roleCodes") Collection<String> roleCodes,
        @Param("societeIds") Collection<Long> societeIds
    );

    @Query(
        "select distinct c from ContactSociete c " +
        "join UserAuthSociete u on u.contactSocieteId = c.id and u.societeId = c.societeId " +
        "join RoleContactSociete r on r.id = u.roleContactSocieteId " +
        "where r.code in :roleCodes"
    )
    List<ContactSociete> findAllByRoleCodes(@Param("roleCodes") Collection<String> roleCodes);
}
