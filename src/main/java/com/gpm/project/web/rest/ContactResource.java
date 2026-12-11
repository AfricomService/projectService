package com.gpm.project.web.rest;

import com.gpm.project.repository.ContactRepository;
import com.gpm.project.service.AclUtilService;
import com.gpm.project.service.ContactService;
import com.gpm.project.service.KeycloakAdminService;
import com.gpm.project.service.dto.ContactDTO;
import com.gpm.project.service.dto.KeycloakUserCreationResultDTO;
import com.gpm.project.web.rest.errors.BadRequestAlertException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import javax.validation.Valid;
import javax.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tech.jhipster.web.util.HeaderUtil;
import tech.jhipster.web.util.PaginationUtil;
import tech.jhipster.web.util.ResponseUtil;

/**
 * REST controller for managing {@link com.gpm.project.domain.Contact}.
 */
@RestController
@RequestMapping("/api")
public class ContactResource {

    private final Logger log = LoggerFactory.getLogger(ContactResource.class);

    private static final String ENTITY_NAME = "projectServiceContact";

    @Value("${jhipster.clientApp.name}")
    private String applicationName;

    private final ContactService contactService;

    private final ContactRepository contactRepository;

    private final KeycloakAdminService keycloakAdminService;

    private final AclUtilService aclUtilService;

    public ContactResource(
        ContactService contactService,
        ContactRepository contactRepository,
        KeycloakAdminService keycloakAdminService,
        AclUtilService aclUtilService
    ) {
        this.contactService = contactService;
        this.contactRepository = contactRepository;
        this.keycloakAdminService = keycloakAdminService;
        this.aclUtilService = aclUtilService;
    }

    /**
     * {@code POST  /contacts} : Create a new contact.
     *
     * @param contactDTO the contactDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new contactDTO, or with status {@code 400 (Bad Request)} if the contact has already an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("/contacts")
    public ResponseEntity<ContactDTO> createContact(@Valid @RequestBody ContactDTO contactDTO) throws URISyntaxException {
        log.debug("REST request to save Contact : {}", contactDTO);
        if (contactDTO.getId() != null) {
            throw new BadRequestAlertException("A new contact cannot already have an ID", ENTITY_NAME, "idexists");
        }
        ContactDTO result = contactService.save(contactDTO);
        return ResponseEntity
            .created(new URI("/api/contacts/" + result.getId()))
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
            .body(result);
    }

    /**
     * {@code PUT  /contacts/:id} : Updates an existing contact.
     *
     * @param id the id of the contactDTO to save.
     * @param contactDTO the contactDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated contactDTO,
     * or with status {@code 400 (Bad Request)} if the contactDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the contactDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/contacts/{id}")
    public ResponseEntity<ContactDTO> updateContact(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody ContactDTO contactDTO
    ) throws URISyntaxException {
        log.debug("REST request to update Contact : {}, {}", id, contactDTO);
        if (contactDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, contactDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        if (!contactRepository.existsById(id)) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }

        ContactDTO result = contactService.update(contactDTO);
        return ResponseEntity
            .ok()
            .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, contactDTO.getId().toString()))
            .body(result);
    }

    /**
     * {@code PATCH  /contacts/:id} : Partial updates given fields of an existing contact, field will ignore if it is null
     *
     * @param id the id of the contactDTO to save.
     * @param contactDTO the contactDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated contactDTO,
     * or with status {@code 400 (Bad Request)} if the contactDTO is not valid,
     * or with status {@code 404 (Not Found)} if the contactDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the contactDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/contacts/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<ContactDTO> partialUpdateContact(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody ContactDTO contactDTO
    ) throws URISyntaxException {
        log.debug("REST request to partial update Contact partially : {}, {}", id, contactDTO);
        if (contactDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, contactDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        if (!contactRepository.existsById(id)) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }

        Optional<ContactDTO> result = contactService.partialUpdate(contactDTO);

        return ResponseUtil.wrapOrNotFound(
            result,
            HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, contactDTO.getId().toString())
        );
    }

    /**
     * {@code GET  /contacts} : get all the contacts.
     *
     * @param pageable the pagination information.
     * @param eagerload flag to eager load entities from relationships (This is applicable for many-to-many).
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of contacts in body.
     */
    @GetMapping("/contacts")
    public ResponseEntity<List<ContactDTO>> getAllContacts(
        @org.springdoc.api.annotations.ParameterObject Pageable pageable,
        @RequestParam(required = false, defaultValue = "false") boolean eagerload
    ) {
        log.debug("REST request to get a page of Contacts");
        Page<ContactDTO> page;
        if (eagerload) {
            page = contactService.findAllWithEagerRelationships(pageable);
        } else {
            page = contactService.findAll(pageable);
        }
        HttpHeaders headers = PaginationUtil.generatePaginationHttpHeaders(ServletUriComponentsBuilder.fromCurrentRequest(), page);
        return ResponseEntity.ok().headers(headers).body(page.getContent());
    }

    /**
     * {@code GET  /contacts/:id} : get the "id" contact.
     *
     * @param id the id of the contactDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the contactDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/contacts/{id}")
    public ResponseEntity<ContactDTO> getContact(@PathVariable Long id) {
        log.debug("REST request to get Contact : {}", id);
        Optional<ContactDTO> contactDTO = contactService.findOne(id);
        return ResponseUtil.wrapOrNotFound(contactDTO);
    }

    /**
     * {@code GET  /contacts/client/:clientId} : get the contacts by "clientId".
     *
     * @param clientId the id of the client to retrieve contacts for.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the list of contactDTO.
     */
    @GetMapping("/contacts/client/{clientId}")
    public ResponseEntity<List<ContactDTO>> findContactsByClientId(@PathVariable Long clientId) {
        log.debug("REST request to get Contacts by clientId : {}", clientId);
        List<ContactDTO> contacts = contactService.findContactsByClientId(clientId);
        return ResponseEntity.ok().body(contacts);
    }

    /**
     * {@code GET  /contacts/client/:clientId/search} : search contacts by "clientId" and "nomPrenom".
     *
     * @param clientId the id of the client to retrieve contacts for.
     * @param nomPrenom the search term for nomPrenom.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the list of matching contactDTO.
     */
    @GetMapping("/contacts/client/{clientId}/search")
    public ResponseEntity<List<ContactDTO>> searchContactsByClientId(
        @PathVariable Long clientId,
        @RequestParam(required = false, defaultValue = "") String nomPrenom
    ) {
        log.debug("REST request to search Contacts by clientId : {} and nomPrenom : {}", clientId, nomPrenom);
        List<ContactDTO> contacts = contactService.searchContactsByClientId(clientId, nomPrenom);
        return ResponseEntity.ok().body(contacts);
    }

    /**
     * {@code DELETE  /contacts/:id} : delete the "id" contact.
     *
     * @param id the id of the contactDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/contacts/{id}")
    public ResponseEntity<Void> deleteContact(@PathVariable Long id) {
        log.debug("REST request to delete Contact : {}", id);
        contactService.delete(id);
        return ResponseEntity
            .noContent()
            .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
            .build();
    }

    /**
     * {@code POST  /contacts/:id/create-keycloak-user} : crée un utilisateur Keycloak pour ce contact.
     *
     * @param id l'id du contact.
     * @return {@code 200 (OK)} si la création a réussi.
     */
    @PostMapping("/contacts/{id}/create-keycloak-user")
    public ResponseEntity<KeycloakUserCreationResultDTO> createKeycloakUser(@PathVariable Long id) {
        log.debug("REST request to create Keycloak user for Contact : {}", id);
        ContactDTO contactDTO = contactService
            .findOne(id)
            .orElseThrow(() -> new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));

        String generatedPassword = keycloakAdminService.createUserFromContact(contactDTO);

        contactDTO.setStatusCompteKeycloak("EN_COURS");
        ContactDTO updatedContact = contactService.update(contactDTO);

        return ResponseEntity.ok(new KeycloakUserCreationResultDTO(updatedContact, generatedPassword));
    }

    /**
     * {@code POST  /contacts/:id/reset-keycloak-password} : réinitialise le mot de passe
     * du compte Keycloak de ce contact.
     *
     * @param id l'id du contact.
     * @return {@code 200 (OK)} avec le nouveau mot de passe généré.
     */
    @PostMapping("/contacts/{id}/reset-keycloak-password")
    public ResponseEntity<KeycloakUserCreationResultDTO> resetKeycloakPassword(@PathVariable Long id) {
        log.debug("REST request to reset Keycloak password for Contact : {}", id);
        ContactDTO contactDTO = contactService
            .findOne(id)
            .orElseThrow(() -> new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));

        String newPassword = keycloakAdminService.resetPasswordForUser(contactDTO.getIdentifiantUnique());

        return ResponseEntity.ok(new KeycloakUserCreationResultDTO(contactDTO, newPassword));
    }

    /**
     * {@code GET  /clients/:clientId/contact-logins} : returns distinct lowercase Keycloak logins (identifiantUnique)
     * of contacts linked to the given client for ACL grants.
     */
    @GetMapping("/clients/{clientId}/contact-logins")
    public ResponseEntity<List<String>> getClientContactLogins(@PathVariable Long clientId) {
        log.debug("REST request to get contact logins for Client : {}", clientId);
        List<String> logins = contactRepository
            .findByClientId(clientId)
            .stream()
            .map(com.gpm.project.domain.Contact::getIdentifiantUnique)
            .filter(login -> login != null && !login.isBlank())
            .map(login -> login.trim().toLowerCase(Locale.ROOT))
            .distinct()
            .collect(Collectors.toList());
        return ResponseEntity.ok(logins);
    }

    /**
     * {@code GET  /clients/codes-by-login} : returns distinct normalized lowercase Client.identifiantUnique codes
     * attached to the given login (via Contact.identifiantUnique or Client.identifiantUnique).
     */
    @GetMapping("/clients/codes-by-login")
    public ResponseEntity<List<String>> getClientCodesByLogin(@RequestParam String login) {
        log.debug("REST request to get client codes for login : {}", login);
        return ResponseEntity.ok(new java.util.ArrayList<>(aclUtilService.resolveClientCodesForLogin(login)));
    }
}
