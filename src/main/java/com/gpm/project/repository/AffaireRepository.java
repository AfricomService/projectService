package com.gpm.project.repository;

import com.gpm.project.domain.Affaire;
import com.gpm.project.domain.enumeration.StatutAffaire;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the Affaire entity.
 */
@Repository
public interface AffaireRepository extends JpaRepository<Affaire, Long> {
    default Optional<Affaire> findOneWithEagerRelationships(Long id) {
        return this.findOneWithToOneRelationships(id);
    }

    default List<Affaire> findAllWithEagerRelationships() {
        return this.findAllWithToOneRelationships();
    }

    default Page<Affaire> findAllWithEagerRelationships(Pageable pageable) {
        return this.findAllWithToOneRelationships(pageable);
    }

    @Query(
        value = "select distinct affaire from Affaire affaire left join fetch affaire.client",
        countQuery = "select count(distinct affaire) from Affaire affaire"
    )
    Page<Affaire> findAllWithToOneRelationships(Pageable pageable);

    @Query("select distinct affaire from Affaire affaire left join fetch affaire.client")
    List<Affaire> findAllWithToOneRelationships();

    @Query("select affaire from Affaire affaire left join fetch affaire.client where affaire.id =:id")
    Optional<Affaire> findOneWithToOneRelationships(@Param("id") Long id);

    List<Affaire> findByClientId(Long clientId);

    List<Affaire> findByClientIdAndDesignationAffaireContainingIgnoreCase(Long clientId, String designationAffaire);

    @Query(
        "select a from Affaire a where a.id in (" +
        "  select e.objectId from AclEntry e where e.objectType = 'AFFAIRE'" +
        "  and e.sidId in :sidIds and (e.canRead = true or e.canWrite = true)" +
        ")"
    )
    Page<Affaire> findAllAccessible(@Param("sidIds") List<Long> sidIds, Pageable pageable);

    @Query(
        value = "select distinct affaire from Affaire affaire left join fetch affaire.client " +
        "where affaire.statut = :statut " +
        "and (:search is null or :search = '' " +
        "     or lower(affaire.designationAffaire) like lower(concat('%', :search, '%')) " +
        "     or lower(affaire.identifiantUnique) like lower(concat('%', :search, '%')) " +
        "     or lower(affaire.client.raisonSociale) like lower(concat('%', :search, '%')) " +
        "     or str(affaire.numAffaire) like concat('%', :search, '%'))",
        countQuery = "select count(distinct affaire) from Affaire affaire " +
        "where affaire.statut = :statut " +
        "and (:search is null or :search = '' " +
        "     or lower(affaire.designationAffaire) like lower(concat('%', :search, '%')) " +
        "     or lower(affaire.identifiantUnique) like lower(concat('%', :search, '%')) " +
        "     or lower(affaire.client.raisonSociale) like lower(concat('%', :search, '%')) " +
        "     or str(affaire.numAffaire) like concat('%', :search, '%'))"
    )
    Page<Affaire> findByStatutAndSearch(@Param("statut") StatutAffaire statut, @Param("search") String search, Pageable pageable);

    @Query(
        value = "select distinct affaire from Affaire affaire left join fetch affaire.client " +
        "where affaire.statut = :statut " +
        "and affaire.id in (" +
        "  select e.objectId from AclEntry e where e.objectType = 'AFFAIRE' " +
        "  and e.sidId in :sidIds and (e.canRead = true or e.canWrite = true)" +
        ") " +
        "and (:search is null or :search = '' " +
        "     or lower(affaire.designationAffaire) like lower(concat('%', :search, '%')) " +
        "     or lower(affaire.identifiantUnique) like lower(concat('%', :search, '%')) " +
        "     or lower(affaire.client.raisonSociale) like lower(concat('%', :search, '%')) " +
        "     or str(affaire.numAffaire) like concat('%', :search, '%'))",
        countQuery = "select count(distinct affaire) from Affaire affaire left join affaire.client clientFilter " +
        "where affaire.statut = :statut " +
        "and affaire.id in (" +
        "  select e.objectId from AclEntry e where e.objectType = 'AFFAIRE' " +
        "  and e.sidId in :sidIds and (e.canRead = true or e.canWrite = true)" +
        ") " +
        "and (:search is null or :search = '' " +
        "     or lower(affaire.designationAffaire) like lower(concat('%', :search, '%')) " +
        "     or lower(affaire.identifiantUnique) like lower(concat('%', :search, '%')) " +
        "     or lower(clientFilter.raisonSociale) like lower(concat('%', :search, '%')) " +
        "     or str(affaire.numAffaire) like concat('%', :search, '%'))"
    )
    Page<Affaire> findByStatutAndSearchAccessible(
        @Param("statut") StatutAffaire statut,
        @Param("search") String search,
        @Param("sidIds") List<Long> sidIds,
        Pageable pageable
    );

    @Query("select distinct affaire from Affaire affaire left join fetch affaire.client where affaire.id in :ids")
    List<Affaire> findByIdInWithClient(@Param("ids") Collection<Long> ids);

    @Query(
        "select distinct affaire from Affaire affaire left join fetch affaire.client " +
        "where affaire.id in :ids " +
        "and affaire.id in (" +
        "  select e.objectId from AclEntry e where e.objectType = 'AFFAIRE' " +
        "  and e.sidId in :sidIds and (e.canRead = true or e.canWrite = true)" +
        ")"
    )
    List<Affaire> findByIdInWithClientAccessible(@Param("ids") Collection<Long> ids, @Param("sidIds") List<Long> sidIds);

    @Query(
        "select a.id from Affaire a " +
        "where lower(a.designationAffaire) like lower(concat('%', :search, '%')) " +
        "   or lower(a.identifiantUnique) like lower(concat('%', :search, '%')) " +
        "   or str(a.numAffaire) like concat('%', :search, '%')"
    )
    List<Long> findIdsBySearch(@Param("search") String search, Pageable pageable);

    @Query("select a.id, a.designationAffaire from Affaire a where a.id in :ids")
    List<Object[]> findLabelsByIds(@Param("ids") List<Long> ids);
}
