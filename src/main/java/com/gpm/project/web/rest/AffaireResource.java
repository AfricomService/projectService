package com.gpm.project.web.rest;

import com.gpm.project.domain.Affaire;
import com.gpm.project.domain.RapportTemplateAffaire;
import com.gpm.project.domain.enumeration.AclPermission;
import com.gpm.project.domain.enumeration.StatutAffaire;
import com.gpm.project.repository.AffaireRepository;
import com.gpm.project.repository.RapportTemplateAffaireRepository;
import com.gpm.project.service.AffaireService;
import com.gpm.project.service.RapportTemplateAffaireService;
import com.gpm.project.service.ReportApiClient;
import com.gpm.project.service.dto.AffaireDTO;
import com.gpm.project.service.dto.AffaireRapportTemplatesUpdateDTO;
import com.gpm.project.service.dto.AffaireWorkOrderDTO;
import com.gpm.project.service.dto.RemoteRapportTemplateDTO;
import com.gpm.project.web.rest.errors.BadRequestAlertException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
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
 * REST controller for managing {@link com.gpm.project.domain.Affaire}.
 */
@RestController
@RequestMapping("/api")
public class AffaireResource {

    private final Logger log = LoggerFactory.getLogger(AffaireResource.class);

    private static final String ENTITY_NAME = "projectServiceAffaire";

    @Value("${jhipster.clientApp.name}")
    private String applicationName;

    private final AffaireService affaireService;

    private final AffaireRepository affaireRepository;

    private final RapportTemplateAffaireService rapportTemplateAffaireService;

    private final ReportApiClient reportApiClient;

    private final RapportTemplateAffaireRepository rapportTemplateAffaireRepository;

    public AffaireResource(AffaireService affaireService, AffaireRepository affaireRepository, RapportTemplateAffaireService rapportTemplateAffaireService, ReportApiClient reportApiClient, RapportTemplateAffaireRepository rapportTemplateAffaireRepository) {
        this.affaireService = affaireService;
        this.affaireRepository = affaireRepository;
        this.rapportTemplateAffaireService = rapportTemplateAffaireService;
        this.reportApiClient = reportApiClient;
        this.rapportTemplateAffaireRepository = rapportTemplateAffaireRepository;
    }

    /**
     * {@code POST  /affaires} : Create a new affaire.
     *
     * @param affaireDTO the affaireDTO to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new affaireDTO, or with status {@code 400 (Bad Request)} if the affaire has already an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("/affaires")
    public ResponseEntity<AffaireDTO> createAffaire(@Valid @RequestBody AffaireDTO affaireDTO) throws URISyntaxException {
        log.debug("REST request to save Affaire : {}", affaireDTO);
        if (affaireDTO.getId() != null) {
            throw new BadRequestAlertException("A new affaire cannot already have an ID", ENTITY_NAME, "idexists");
        }
        int random8Digits = ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
        affaireDTO.setNumAffaire(random8Digits);
        affaireDTO.setStatut(StatutAffaire.Brouillon);
        AffaireDTO result = affaireService.save(affaireDTO);
        return ResponseEntity
            .created(new URI("/api/affaires/" + result.getId()))
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
            .body(result);
    }

    /**
     * {@code PUT  /affaires/:id} : Updates an existing affaire.
     *
     * @param id the id of the affaireDTO to save.
     * @param affaireDTO the affaireDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated affaireDTO,
     * or with status {@code 400 (Bad Request)} if the affaireDTO is not valid,
     * or with status {@code 500 (Internal Server Error)} if the affaireDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/affaires/{id}")
    public ResponseEntity<AffaireDTO> updateAffaire(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody AffaireDTO affaireDTO
    ) throws URISyntaxException {
        log.debug("REST request to update Affaire : {}, {}", id, affaireDTO);
        if (affaireDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, affaireDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        if (!affaireRepository.existsById(id)) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }

        AffaireDTO result = affaireService.update(affaireDTO);
        return ResponseEntity
            .ok()
            .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, affaireDTO.getId().toString()))
            .body(result);
    }

    @GetMapping("/affaires/updateSocieteAssociees")
    public ResponseEntity<String> updateSocieteAssociees(@RequestParam List<Long> societeIds, @RequestParam("affaireId") Long affaireId) {
        affaireService.updateSocieteAssociees(affaireId, societeIds);
        return ResponseEntity.ok("Societes updated successfully");
    }

    /**
     * {@code PATCH  /affaires/:id} : Partial updates given fields of an existing affaire, field will ignore if it is null
     *
     * @param id the id of the affaireDTO to save.
     * @param affaireDTO the affaireDTO to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated affaireDTO,
     * or with status {@code 400 (Bad Request)} if the affaireDTO is not valid,
     * or with status {@code 404 (Not Found)} if the affaireDTO is not found,
     * or with status {@code 500 (Internal Server Error)} if the affaireDTO couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/affaires/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<AffaireDTO> partialUpdateAffaire(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody AffaireDTO affaireDTO
    ) throws URISyntaxException {
        log.debug("REST request to partial update Affaire partially : {}, {}", id, affaireDTO);
        if (affaireDTO.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, affaireDTO.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        if (!affaireRepository.existsById(id)) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }

        Optional<AffaireDTO> result = affaireService.partialUpdate(affaireDTO);

        return ResponseUtil.wrapOrNotFound(
            result,
            HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, affaireDTO.getId().toString())
        );
    }

    /**
     * {@code GET  /affaires} : get all the affaires.
     *
     * @param pageable the pagination information.
     * @param eagerload flag to eager load entities from relationships (This is applicable for many-to-many).
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of affaires in body.
     */
    @GetMapping("/affaires")
    public ResponseEntity<List<AffaireDTO>> getAllAffaires(
        @org.springdoc.api.annotations.ParameterObject Pageable pageable,
        @RequestParam(required = false, defaultValue = "false") boolean eagerload
    ) {
        log.debug("REST request to get a page of Affaires");
        Page<AffaireDTO> page;
        //        if (eagerload) {
        //            page = affaireService.findAllWithEagerRelationships(pageable);
        //        } else {
        page = affaireService.findAll(pageable);
        //        }
        HttpHeaders headers = PaginationUtil.generatePaginationHttpHeaders(ServletUriComponentsBuilder.fromCurrentRequest(), page);
        return ResponseEntity.ok().headers(headers).body(page.getContent());
    }

    /**
     * {@code GET  /affaires/:id} : get the "id" affaire.
     *
     * @param id the id of the affaireDTO to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the affaireDTO, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/affaires/{id}")
    public ResponseEntity<AffaireDTO> getAffaire(@PathVariable Long id) {
        log.debug("REST request to get Affaire : {}", id);
        Optional<AffaireDTO> affaireDTO = affaireService.findOne(id);
        return ResponseUtil.wrapOrNotFound(affaireDTO);
    }

    @GetMapping("/find-societe-id-by-affaire-id/{affaireId}")
    public Long getAffaireById(@PathVariable Long affaireId) {
        log.debug("REST request to get Affaire : {}", affaireId);
        return affaireRepository.findById(affaireId).get().getSocieteId();
    }

    @GetMapping("/matricules-to-grant-permission")
    public ResponseEntity<List<String>> getMatriculesToGrantPermission(@RequestParam String roleCode, @RequestParam Long societeId) {
        return ResponseEntity.ok(affaireService.getMatriculesToGrantPermission(roleCode, societeId));
    }

    /**
     * {@code GET  /affaires/:affaireId/acl-info} : returns societeId, clientId and responsable projet logins for ACL resolution.
     */
    @GetMapping("/affaires/{affaireId}/acl-info")
    public ResponseEntity<com.gpm.project.service.dto.AffaireAclInfoDTO> getAffaireAclInfo(@PathVariable Long affaireId) {
        log.debug("REST request to get ACL info for Affaire : {}", affaireId);
        return ResponseUtil.wrapOrNotFound(affaireService.getAffaireAclInfo(affaireId));
    }

    @GetMapping("/affaires/{affaireId}/societe-ids-contacts")
    public ResponseEntity<List<Long>> getSocieteIdsForContacts(@PathVariable Long affaireId) {
        return ResponseEntity.ok(affaireService.findSocieteIdsForContacts(affaireId));
    }

    /**
     * {@code GET  /affaires/client/:clientId} : get the affaires by "clientId".
     *
     * @param clientId the id of the client to retrieve affaires for.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the list of affaireDTO.
     */
    @GetMapping("/affaires/client/{clientId}")
    public ResponseEntity<List<AffaireDTO>> findAffairesByClientId(@PathVariable Long clientId) {
        log.debug("REST request to get Affaires by clientId : {}", clientId);
        List<AffaireDTO> affaires = affaireService.findAffairesByClientId(clientId);
        return ResponseEntity.ok().body(affaires);
    }

    /**
     * {@code GET  /affaires/by-statut} : get affaires filtered by statut, with optional search, paginated.
     *
     * @param statut   the statut to filter by (ex: ExecutionDesTravaux).
     * @param search   optional free-text search term.
     * @param pageable pagination info.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of matching affaires.
     */
    @GetMapping("/affaires/by-statut")
    public ResponseEntity<List<AffaireDTO>> getAffairesByStatut(
        @RequestParam StatutAffaire statut,
        @RequestParam(required = false, defaultValue = "") String search,
        @org.springdoc.api.annotations.ParameterObject Pageable pageable
    ) {
        log.debug("REST request to get Affaires by statut : {} and search : {}", statut, search);
        Page<AffaireDTO> page = affaireService.findByStatutAndSearch(statut, search, pageable);
        HttpHeaders headers = PaginationUtil.generatePaginationHttpHeaders(ServletUriComponentsBuilder.fromCurrentRequest(), page);
        return ResponseEntity.ok().headers(headers).body(page.getContent());
    }

    /**
     * {@code GET  /affaires/work-order-options} : minimalist paginated Affaires for WorkOrder selection (ACL-filtered).
     */
    @GetMapping("/affaires/work-order-options")
    public ResponseEntity<List<AffaireWorkOrderDTO>> getAffairesForWorkOrderOptions(
        @RequestParam StatutAffaire statut,
        @RequestParam(required = false, defaultValue = "") String search,
        @org.springdoc.api.annotations.ParameterObject Pageable pageable
    ) {
        log.debug("REST request to get AffaireWorkOrderDTO options by statut : {} and search : {}", statut, search);
        Page<AffaireWorkOrderDTO> page = affaireService.findWorkOrderOptions(statut, search, pageable);
        HttpHeaders headers = PaginationUtil.generatePaginationHttpHeaders(ServletUriComponentsBuilder.fromCurrentRequest(), page);
        return ResponseEntity.ok().headers(headers).body(page.getContent());
    }

    /**
     * {@code GET  /affaires/:id/work-order-view} : minimalist single Affaire view for WorkOrder (READ ACL enforced).
     */
    @GetMapping("/affaires/{id}/work-order-view")
    public ResponseEntity<AffaireWorkOrderDTO> getAffaireWorkOrderView(@PathVariable Long id) {
        log.debug("REST request to get AffaireWorkOrderDTO view for id : {}", id);
        return ResponseUtil.wrapOrNotFound(affaireService.findWorkOrderView(id));
    }

    /**
     * {@code GET  /affaires/work-order-views} : batch minimalist Affaire views for WorkOrder list (ACL-filtered).
     */
    @GetMapping("/affaires/work-order-views")
    public ResponseEntity<List<AffaireWorkOrderDTO>> getAffaireWorkOrderViews(@RequestParam List<Long> ids) {
        log.debug("REST request to get AffaireWorkOrderDTO views for ids : {}", ids);
        return ResponseEntity.ok().body(affaireService.findWorkOrderViewsByIds(ids));
    }

    /**
     * {@code GET  /affaires/search-ids} : ids des affaires correspondant à un terme de recherche.
     *
     * @param search le terme recherché (désignation, identifiant unique ou numéro).
     * @return la liste des ids (vide si le terme est vide).
     */
    @GetMapping("/affaires/search-ids")
    public ResponseEntity<List<Long>> searchAffaireIds(@RequestParam(required = false, defaultValue = "") String search) {
        log.debug("REST request to search Affaire ids : {}", search);
        return ResponseEntity.ok().body(affaireService.findIdsBySearch(search));
    }

    /**
     * {@code GET  /affaires/labels} : id -> désignation pour une liste d'ids (sans ACL).
     */
    @GetMapping("/affaires/labels")
    public ResponseEntity<java.util.Map<Long, String>> getAffaireLabels(@RequestParam List<Long> ids) {
        return ResponseEntity.ok().body(affaireService.findLabelsByIds(ids));
    }

    /**
     * {@code DELETE  /affaires/:id} : delete the "id" affaire.
     *
     * @param id the id of the affaireDTO to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/affaires/{id}")
    public ResponseEntity<Void> deleteAffaire(@PathVariable Long id) {
        log.debug("REST request to delete Affaire : {}", id);
        affaireService.delete(id);
        return ResponseEntity
            .noContent()
            .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
            .build();
    }

    /**
     * {@code GET  /affaires/client/:clientId/search} : search affaires by clientId and designationAffaire.
     *
     * @param clientId the id of the client to retrieve affaires for.
     * @param designation the search term to filter by designationAffaire.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the list of matching affaireDTO.
     */
    @GetMapping("/affaires/client/{clientId}/search")
    public ResponseEntity<List<AffaireDTO>> searchAffairesByClientId(
        @PathVariable Long clientId,
        @RequestParam(required = false, defaultValue = "") String designation
    ) {
        log.debug("REST request to search Affaires by clientId : {} and designation : {}", clientId, designation);
        List<AffaireDTO> affaires = affaireService.searchAffairesByClientIdAndDesignation(clientId, designation);
        return ResponseEntity.ok().body(affaires);
    }

    @PatchMapping("/affaires/{affaireId}/statut")
    public ResponseEntity<Void> changeStatut(@PathVariable Long affaireId, @RequestParam String statut) {
        affaireService.changeStatut(statut, affaireId);
        return ResponseEntity.ok().build();
    }

//    // GET /api/affaires/{id}/rapport-templates → pour pré-cocher la liste à l'ouverture de l'affaire
//    @GetMapping("/affaires/{id}/rapport-templates")
//    public ResponseEntity<List<Long>> getAffaireRapportTemplateIds(@PathVariable Long id) {
//        log.debug("REST request to get rapport template ids for Affaire : {}", id);
//        return ResponseEntity.ok(rapportTemplateAffaireService.getAssignedTemplateIds(id));
//    }

    // variante si le front veut directement le détail des templates associés (labels, description…)
    @GetMapping("/affaires/{id}/rapport-templates/details")
    public ResponseEntity<List<RemoteRapportTemplateDTO>> getAffaireRapportTemplates(@PathVariable Long id) {
        log.debug("REST request to get rapport templates for Affaire : {}", id);
        return ResponseEntity.ok(rapportTemplateAffaireService.getAssignedTemplates(id));
    }

//    // PUT /api/affaires/{id}/rapport-templates → body : { "rapportTemplateIds": [1, 5, 9] }
//    @PutMapping("/affaires/{id}/rapport-templates")
//    public ResponseEntity<Void> setAffaireRapportTemplates(
//        @PathVariable Long id,
//        @Valid @RequestBody AffaireRapportTemplatesUpdateDTO dto
//    ) throws URISyntaxException {
//        log.debug("REST request to set rapport templates for Affaire : {}", id);
//        rapportTemplateAffaireService.replaceAssignments(id, dto.getRapportTemplateIds());
//        return ResponseEntity.ok().build();
//    }

    @GetMapping("/affaires/rapport-templates")
    public ResponseEntity<List<RemoteRapportTemplateDTO>> getAllRapportTemplates() {
        log.debug("REST request to get all rapport templates");
        return ResponseEntity.ok(reportApiClient.getTemplates(0, 1000, false).getContent());
    }

    @GetMapping("/affaires/rapport-templates/by-ids")
    public ResponseEntity<List<RemoteRapportTemplateDTO>> getRapportTemplatesByIds(
        @RequestParam("ids") List<Long> ids
    ) {
        log.debug("REST request to get rapport templates by ids: {}", ids);

        List<RemoteRapportTemplateDTO> templates =
            reportApiClient.getTemplates(0, 1000, false).getContent();

        List<RemoteRapportTemplateDTO> filteredTemplates = templates.stream()
            .filter(template -> ids.contains(template.getId()))
            .collect(Collectors.toList());

        return ResponseEntity.ok(filteredTemplates);
    }

    @GetMapping("/rapport-templates/by-affaire-id")
    public ResponseEntity<List<RemoteRapportTemplateDTO>> getRapportTemplatesByAffaireId(
        @RequestParam("affaireId") Long affaireId
    ) {
        log.debug("REST request to get rapport templates by ids: {}");

        List<Long> rapportTemplatesId = rapportTemplateAffaireRepository.findByAffaireId(affaireId).stream().map(RapportTemplateAffaire::getRapportTemplateId).toList();

        List<RemoteRapportTemplateDTO> templates =
            reportApiClient.getTemplates(0, 1000, false).getContent();

        List<RemoteRapportTemplateDTO> filteredTemplates = templates.stream()
            .filter(template -> rapportTemplatesId.contains(template.getId()))
            .collect(Collectors.toList());

        return ResponseEntity.ok(filteredTemplates);
    }

    /**
     * IDs des rapport templates associés à l'affaire (pour pré-cocher la sélection).
     */
    @GetMapping("/affaires/{id}/rapport-templates")
    public ResponseEntity<List<Long>> getAffaireRapportTemplateIds(@PathVariable Long id) {
        log.debug("REST request to get rapport template ids for Affaire : {}", id);
        return ResponseEntity.ok(rapportTemplateAffaireService.getAssignedTemplateIds(id));
    }

    /**
     * Remplace la sélection de rapport templates de l'affaire.
     * Body : { "rapportTemplateIds": [1, 5, 9] }
     */
    @PutMapping("/affaires/{id}/rapport-templates")
    public ResponseEntity<Void> setAffaireRapportTemplates(
        @PathVariable Long id,
        @Valid @RequestBody AffaireRapportTemplatesUpdateDTO dto
    ) {
        log.debug("REST request to set rapport templates for Affaire : {}", id);
        rapportTemplateAffaireService.replaceAssignments(id, dto.getRapportTemplateIds());
        return ResponseEntity.ok().build();
    }
}
