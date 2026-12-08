package com.gpm.project.repository;

import com.gpm.project.domain.Contact;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the Contact entity.
 */
@Repository
public interface ContactRepository extends JpaRepository<Contact, Long> {
    default Optional<Contact> findOneWithEagerRelationships(Long id) {
        return this.findOneWithToOneRelationships(id);
    }

    default List<Contact> findAllWithEagerRelationships() {
        return this.findAllWithToOneRelationships();
    }

    default Page<Contact> findAllWithEagerRelationships(Pageable pageable) {
        return this.findAllWithToOneRelationships(pageable);
    }

    @Query(
        value = "select distinct contact from Contact contact left join fetch contact.client",
        countQuery = "select count(distinct contact) from Contact contact"
    )
    Page<Contact> findAllWithToOneRelationships(Pageable pageable);

    @Query("select distinct contact from Contact contact left join fetch contact.client")
    List<Contact> findAllWithToOneRelationships();

    @Query("select contact from Contact contact left join fetch contact.client where contact.id =:id")
    Optional<Contact> findOneWithToOneRelationships(@Param("id") Long id);

    List<Contact> findByClientId(Long clientId);

    List<Contact> findByClientIdAndNomPrenomContainingIgnoreCase(Long clientId, String nomPrenom);

    List<Contact> findByStatusCompteKeycloak(String statusCompteKeycloak);

    @Query(
        "select distinct c.client.identifiantUnique from Contact c " +
        "where c.identifiantUnique is not null and lower(trim(c.identifiantUnique)) = lower(trim(:login)) " +
        "and c.client.identifiantUnique is not null"
    )
    List<String> findClientIdentifiantsByContactLogin(@Param("login") String login);
}
