package com.gpm.project.repository;

import com.gpm.project.domain.Client;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the Client entity.
 */
@SuppressWarnings("unused")
@Repository
public interface ClientRepository extends JpaRepository<Client, Long> {

    @Query("select c from Client c where c.status is null or c.status <> :status")
    Page<Client> findAllByStatusNot(@Param("status") String status, Pageable pageable);

    boolean existsByRaisonSociale(String raisonSociale);

    @Query(
        "select distinct c.identifiantUnique from Client c " +
        "where c.identifiantUnique is not null and lower(trim(c.identifiantUnique)) = lower(trim(:login))"
    )
    List<String> findIdentifiantsByLogin(@Param("login") String login);

    @Query("select c.identifiantUnique from Client c where c.id = :id")
    Optional<String> findIdentifiantUniqueById(@Param("id") Long id);

    List<Client> findAllByIdIn(Collection<Long> ids);
}
