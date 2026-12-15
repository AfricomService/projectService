package com.gpm.project.service;

import com.gpm.project.client.UserRestClient;
import com.gpm.project.domain.*;
import com.gpm.project.domain.enumeration.AclPermission;
import com.gpm.project.domain.enumeration.StatutAffaire;
import com.gpm.project.repository.*;
import com.gpm.project.security.AuthoritiesConstants; // << ACL
import com.gpm.project.security.SecurityUtils;
import com.gpm.project.service.dto.AffaireAclInfoDTO;
import com.gpm.project.service.dto.AffaireDTO;
import com.gpm.project.service.dto.AffaireWorkOrderDTO;
import com.gpm.project.service.dto.SocieteRefDTO;
import com.gpm.project.service.mapper.AffaireMapper;
import com.gpm.project.web.rest.errors.BadRequestAlertException;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException; // << ACL
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service Implementation for managing {@link Affaire}.
 */
@Service
@Transactional
public class AffaireService {

    private static final String OBJECT_TYPE = "AFFAIRE"; // matches acl_entry.object_type

    private final Logger log = LoggerFactory.getLogger(AffaireService.class);

    private final AffaireRepository affaireRepository;

    private final AffaireMapper affaireMapper;

    private final UserRestClient userRestClient;

    private final AffaireSocieteAdjRepository affaireSocieteAdjRepository;

    private final NumsequentielleService numsequentielleService;

    private final AclUtilService aclUtilService;

    private final RoleContactSocieteRepository roleContactSocieteRepository;

    private final UserAuthSocieteRepository userAuthSocieteRepository;

    private final ContactSocieteRepository contactSocieteRepository;

    private final SocieteRepository societeRepository;

    private final ClientRepository clientRepository;

    private final ContactRepository contactRepository;

    public AffaireService(
        AffaireRepository affaireRepository,
        AffaireMapper affaireMapper,
        UserRestClient userRestClient,
        AffaireSocieteAdjRepository affaireSocieteAdjRepository,
        NumsequentielleService numsequentielleService,
        AclUtilService aclUtilService,
        RoleContactSocieteRepository roleContactSocieteRepository,
        UserAuthSocieteRepository userAuthSocieteRepository,
        ContactSocieteRepository contactSocieteRepository,
        SocieteRepository societeRepository,
        ClientRepository clientRepository,
        ContactRepository contactRepository
    ) {
        this.affaireRepository = affaireRepository;
        this.affaireMapper = affaireMapper;
        this.userRestClient = userRestClient;
        this.affaireSocieteAdjRepository = affaireSocieteAdjRepository;
        this.numsequentielleService = numsequentielleService;
        this.aclUtilService = aclUtilService;
        this.roleContactSocieteRepository = roleContactSocieteRepository;
        this.userAuthSocieteRepository = userAuthSocieteRepository;
        this.contactSocieteRepository = contactSocieteRepository;
        this.societeRepository = societeRepository;
        this.clientRepository = clientRepository;
        this.contactRepository = contactRepository;
    }

    public void changeStatut(String newStatut, Long affaireId) {
        assertCanChangeStatut(affaireId); // replaces assertWrite

        Affaire affaire = affaireRepository.findById(affaireId).orElseThrow(() -> new RuntimeException("Affaire not found"));

        try {
            StatutAffaire statut = StatutAffaire.valueOf(newStatut);
            affaire.setStatut(statut);

            switch (statut) {
                case EtudeOpportunite:
                    syncClientsAcl(affaire, affaireId);
                    break;
                case ExecutionDesTravaux:
                    // Works for a first activation AND for a reactivation after Fin:
                    // 1. everybody drops to READ only (creator, logistique, societes, client, old responsable)
                    aclUtilService.makeReadOnlyForAll(OBJECT_TYPE, affaireId);

                    // 2. only the current project manager gets WRITE
                    String responsable = affaire.getResponsableProjetUserLogin();
                    if (responsable != null && !responsable.isBlank()) {
                        aclUtilService.grantToUser(OBJECT_TYPE, affaireId, responsable, AclPermission.WRITE);
                    }

                    // 3. client (demandeur + finale) + attached companies keep READ
                    syncClientsAcl(affaire, affaireId);
                    syncSocietesAcl(affaireId, affaire.getSocieteId());
                    break;
                case ClotureProjet:
                    break;
                case Fin:
                    aclUtilService.makeReadOnlyForAll(OBJECT_TYPE, affaireId);
                    break;
                default:
                    break;
            }
        } catch (IllegalArgumentException e) {
            throw new RuntimeException("Statut invalide : " + newStatut);
        }

        affaire.setUpdatedAt(ZonedDateTime.now());
        affaire.setUpdatedBy(SecurityUtils.getCurrentUserLogin().orElse("SYSTEM"));
        affaireRepository.save(affaire);
    }

    // << ACL : who may change the statut
    private void assertCanChangeStatut(Long id) {
        boolean privileged = SecurityUtils.hasCurrentUserAnyOfAuthorities(
            AuthoritiesConstants.ADMIN,
            AuthoritiesConstants.ACTIVATE_AFFAIRE
        );
        if (!privileged && !aclUtilService.canWrite(OBJECT_TYPE, id)) {
            throw new AccessDeniedException("Pas d'accès en écriture à l'affaire " + id);
        }
    }

    /**
     * Save a affaire.
     *
     * @param affaireDTO the entity to save.
     * @return the persisted entity.
     */

    public AffaireDTO save(AffaireDTO affaireDTO) {
        log.debug("Request to save Affaire : {}", affaireDTO);

        ZonedDateTime now = ZonedDateTime.now();
        String currentLogin = SecurityUtils.getCurrentUserLogin().orElseThrow(() -> new RuntimeException("Current user login not found"));

        affaireDTO.setCreatedAt(now);
        affaireDTO.setUpdatedAt(now);
        affaireDTO.setCreatedBy(currentLogin);
        affaireDTO.setUpdatedBy(currentLogin);
        affaireDTO.setCreatedByUserLogin(userRestClient.getCurrentUserId());
        affaireDTO.setUpdatedByUserLogin(userRestClient.getCurrentUserId());
        String identifiantSaisi = affaireDTO.getIdentifiantUnique() == null ? "" : affaireDTO.getIdentifiantUnique().trim();
        if (identifiantSaisi.isEmpty()) {
            // Ancienne logique : génération automatique
            affaireDTO.setIdentifiantUnique(numsequentielleService.genererIdentifiantAffaire("AFFAIRE"));
        } else {
            // Valeur saisie : on la garde telle quelle, l'unicité est garantie par la contrainte DB
            affaireDTO.setIdentifiantUnique(identifiantSaisi);
        }

        Affaire affaire;
        try {
            // saveAndFlush (et non save) : force l'INSERT immédiatement pour que la violation
            // de contrainte soit levée ici et pas plus tard au commit de la transaction.
            affaire = affaireRepository.saveAndFlush(affaireMapper.toEntity(affaireDTO));
        } catch (DataIntegrityViolationException e) {
            String cause = e.getMostSpecificCause().getMessage();
            if (cause != null && cause.contains("ux_affaire_identifiant_unique")) {
                throw new BadRequestAlertException(
                    "Cet identifiant unique est déjà utilisé : " + identifiantSaisi,
                    "projectServiceAffaire",
                    "identifiantuniqueexists"
                );
            }
            throw e;
        }
        Long affaireId = affaire.getId();
        Long societeId = affaire.getSocieteId();

        // 1. Creator: READ + WRITE
        aclUtilService.grantOwner(OBJECT_TYPE, affaireId, currentLogin);

        // 2. Company logistics contacts: WRITE
        grantRolePermission("LOGISTIQUE", societeId, affaireId, AclPermission.WRITE);

        // 3. Project manager: READ
        if (affaireDTO.getResponsableProjetUserLogin() != null && !affaireDTO.getResponsableProjetUserLogin().isBlank()) {
            aclUtilService.grantToUser(OBJECT_TYPE, affaireId, affaireDTO.getResponsableProjetUserLogin(), AclPermission.READ);
        }

        // 4. Company-level READ for all current & future contacts of principal + intermediate societies
        syncSocietesAcl(affaireId, societeId);

        return withPermissions(affaireMapper.toDto(affaire));
    }

    private void syncSocietesAcl(Long affaireId, Long principalSocieteId) {
        if (affaireId == null) {
            return;
        }
        Set<Long> societeIds = new LinkedHashSet<>();
        if (principalSocieteId != null) {
            societeIds.add(principalSocieteId);
        }
        affaireSocieteAdjRepository
            .findByAffaireId(affaireId)
            .stream()
            .map(AffaireSocieteAdj::getSocieteId)
            .filter(Objects::nonNull)
            .forEach(societeIds::add);

        List<String> societeCodes = societeIds.isEmpty()
            ? Collections.emptyList()
            : societeRepository
                .findAllByIdIn(societeIds)
                .stream()
                .map(Societe::getIdentifiantUnique)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        aclUtilService.syncSocieteReadPermissions(OBJECT_TYPE, affaireId, societeCodes);
    }

    private void syncClientReadPermissionsIfActive(Affaire affaire) {
        if (affaire == null || affaire.getStatut() == null) {
            return;
        }
        switch (affaire.getStatut()) {
            case EtudeOpportunite:
            case ExecutionDesTravaux:
            case ClotureProjet:
            case Fin:
                syncClientsAcl(affaire, affaire.getId());
                break;
            default:
                break;
        }
    }

    private void syncClientsAcl(Affaire affaire, Long affaireId) {
        if (affaire == null || affaireId == null) {
            return;
        }
        Set<String> clientCodes = new LinkedHashSet<>();
        Set<Long> clientIdsToFetch = new LinkedHashSet<>();

        if (affaire.getClient() != null) {
            String directCode = affaire.getClient().getIdentifiantUnique();
            if (directCode != null && !directCode.isBlank()) {
                clientCodes.add(directCode.trim());
            } else if (affaire.getClient().getId() != null) {
                clientIdsToFetch.add(affaire.getClient().getId());
            }
        }
        if (affaire.getClientCommande() != null) {
            clientIdsToFetch.add(affaire.getClientCommande());
        }
        if (!clientIdsToFetch.isEmpty()) {
            clientRepository
                .findAllByIdIn(clientIdsToFetch)
                .stream()
                .map(Client::getIdentifiantUnique)
                .filter(code -> code != null && !code.isBlank())
                .map(String::trim)
                .forEach(clientCodes::add);
        }

        aclUtilService.syncClientReadPermissions(OBJECT_TYPE, affaireId, clientCodes);
    }

    private void grantRolePermission(String roleCode, Long societeId, Long affaireId, AclPermission permission) {
        RoleContactSociete role = roleContactSocieteRepository
            .findByCode(roleCode)
            .orElseThrow(() -> new RuntimeException("RoleContactSociete " + roleCode + " not found"));

        List<UserAuthSociete> userAuthSocietes = userAuthSocieteRepository.findAllByRoleContactSocieteIdAndSocieteId(
            role.getId(),
            societeId
        );

        for (UserAuthSociete userAuthSociete : userAuthSocietes) {
            contactSocieteRepository
                .findById(userAuthSociete.getContactSocieteId())
                .map(ContactSociete::getMatricule)
                .filter(matricule -> matricule != null && !matricule.trim().isEmpty())
                .ifPresent(matricule -> aclUtilService.grantToUser(OBJECT_TYPE, affaireId, matricule.toLowerCase(), permission));
        }
    }

    public List<String> getMatriculesToGrantPermission(String roleCode, Long societeId) {
        if (roleCode == null || roleCode.isBlank() || societeId == null) {
            return Collections.emptyList();
        }
        Optional<RoleContactSociete> roleOpt = roleContactSocieteRepository.findByCode(roleCode);
        if (roleOpt.isEmpty()) {
            log.warn("RoleContactSociete {} not found", roleCode);
            return Collections.emptyList();
        }

        return userAuthSocieteRepository
            .findAllByRoleContactSocieteIdAndSocieteId(roleOpt.get().getId(), societeId)
            .stream()
            .map(UserAuthSociete::getContactSocieteId)
            .map(contactSocieteRepository::findById)
            .filter(Optional::isPresent)
            .map(Optional::get)
            .map(ContactSociete::getMatricule)
            .filter(matricule -> matricule != null && !matricule.trim().isEmpty())
            .collect(Collectors.toList());
    }

    /**
     * Resolves ACL-relevant fields for an {@link Affaire} without imposing caller-side ACL filtering.
     */
    @Transactional(readOnly = true)
    public Optional<AffaireAclInfoDTO> getAffaireAclInfo(Long affaireId) {
        if (affaireId == null) {
            return Optional.empty();
        }
        return affaireRepository
            .findById(affaireId)
            .map(affaire -> {
                AffaireAclInfoDTO info = new AffaireAclInfoDTO();
                info.setSocieteId(affaire.getSocieteId());
                info.setSocieteIntermediaireIds(
                    affaireSocieteAdjRepository
                        .findByAffaireId(affaireId)
                        .stream()
                        .map(AffaireSocieteAdj::getSocieteId)
                        .filter(sId -> sId != null && !sId.equals(affaire.getSocieteId()))
                        .distinct()
                        .collect(Collectors.toList())
                );
                if (affaire.getClient() != null) {
                    info.setClientId(affaire.getClient().getId());
                    String clientCode = affaire.getClient().getIdentifiantUnique();
                    if ((clientCode == null || clientCode.isBlank()) && affaire.getClient().getId() != null) {
                        clientCode = clientRepository.findIdentifiantUniqueById(affaire.getClient().getId()).orElse(null);
                    }
                    info.setClientIdentifiantUnique(clientCode);
                }
                if (affaire.getClientCommande() != null) {
                    info.setClientCommandeId(affaire.getClientCommande());
                    clientRepository
                        .findIdentifiantUniqueById(affaire.getClientCommande())
                        .ifPresent(info::setClientCommandeIdentifiantUnique);
                }
                info.setResponsableProjetId(affaire.getResponsableProjetId());
                info.setResponsableProjetUserLogin(affaire.getResponsableProjetUserLogin());
                if (affaire.getResponsableProjetId() != null && !affaire.getResponsableProjetId().isBlank()) {
                    try {
                        Long contactSocieteId = Long.parseLong(affaire.getResponsableProjetId().trim());
                        contactSocieteRepository
                            .findById(contactSocieteId)
                            .map(ContactSociete::getMatricule)
                            .filter(m -> m != null && !m.isBlank())
                            .ifPresent(info::setResponsableProjetMatricule);
                    } catch (NumberFormatException ignored) {
                        // responsableProjetId may already hold a non-numeric cross-service key or login
                    }
                }
                return info;
            });
    }

    /**
     * Ids des sociétés dont les contacts peuvent être affectés à l'affaire :
     * société principale (en premier) + sociétés intermédiaires, sans doublon.
     */
    @Transactional(readOnly = true)
    public List<Long> findSocieteIdsForContacts(Long affaireId) {
        Affaire affaire = affaireRepository
            .findById(affaireId)
            .orElseThrow(() -> new RuntimeException("Affaire not found : " + affaireId));

        Set<Long> ids = new LinkedHashSet<>();
        if (affaire.getSocieteId() != null) {
            ids.add(affaire.getSocieteId());
        }
        affaireSocieteAdjRepository
            .findByAffaireId(affaireId)
            .stream()
            .map(AffaireSocieteAdj::getSocieteId)
            .filter(java.util.Objects::nonNull)
            .forEach(ids::add);

        return new ArrayList<>(ids);
    }

    /**
     * Update a affaire.
     *
     * @param affaireDTO the entity to save.
     * @return the persisted entity.
     */
    public AffaireDTO update(AffaireDTO affaireDTO) {
        log.debug("Request to update Affaire : {}", affaireDTO);
        assertWrite(affaireDTO.getId()); // << ACL
        Affaire affaire = affaireMapper.toEntity(affaireDTO);
        affaire = affaireRepository.save(affaire);
        syncSocietesAcl(affaire.getId(), affaire.getSocieteId());
        syncClientReadPermissionsIfActive(affaire);
        return withPermissions(affaireMapper.toDto(affaire));
    }

    public void updateSocieteAssociees(Long affaireId, List<Long> societeIds) {
        assertWrite(affaireId); // << ACL

        affaireSocieteAdjRepository.deleteByAffaireId(affaireId);

        if (societeIds != null && !societeIds.isEmpty()) {
            societeIds.forEach(cl -> {
                AffaireSocieteAdj affaireSocieteAdj = new AffaireSocieteAdj();
                affaireSocieteAdj.setSocieteId(cl.longValue());
                affaireSocieteAdj.setAffaireId(affaireId);
                affaireSocieteAdjRepository.save(affaireSocieteAdj);
            });
        }

        Long principalSocieteId = affaireRepository.findById(affaireId).map(Affaire::getSocieteId).orElse(null);
        syncSocietesAcl(affaireId, principalSocieteId);
    }

    /**
     * Partially update a affaire.
     *
     * @param affaireDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Optional<AffaireDTO> partialUpdate(AffaireDTO affaireDTO) {
        log.debug("Request to partially update Affaire : {}", affaireDTO);
        assertWrite(affaireDTO.getId()); // << ACL

        return affaireRepository
            .findById(affaireDTO.getId())
            .map(existingAffaire -> {
                affaireMapper.partialUpdate(existingAffaire, affaireDTO);

                return existingAffaire;
            })
            .map(affaireRepository::save)
            .map(saved -> {
                syncSocietesAcl(saved.getId(), saved.getSocieteId());
                syncClientReadPermissionsIfActive(saved);
                return saved;
            })
            .map(affaireMapper::toDto)
            .map(this::withPermissions);
    }

    /**
     * Get all the affaires.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Page<AffaireDTO> findAll(Pageable pageable) {
        log.debug("Request to get all Affaires");

        // << ACL : bypass admin
        if (SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.ADMIN)) {
            return withPermissionsBatch(affaireRepository.findAll(pageable).map(affaireMapper::toDto));
        }

        // << ACL : seulement les affaires accessibles (filtrage en base, pagination préservée)
        List<Long> sidIds = aclUtilService.getCurrentUserSids().stream().map(AclSid::getId).collect(Collectors.toList());
        if (sidIds.isEmpty()) {
            return Page.empty(pageable);
        }
        return withPermissionsBatch(affaireRepository.findAllAccessible(sidIds, pageable).map(affaireMapper::toDto));
    }

    /**
     * Get all the affaires with eager load of many-to-many relationships.
     *
     * @return the list of entities.
     */
    public Page<AffaireDTO> findAllWithEagerRelationships(Pageable pageable) {
        return withPermissionsBatch(affaireRepository.findAllWithEagerRelationships(pageable).map(affaireMapper::toDto));
    }

    private Page<AffaireDTO> withPermissionsBatch(Page<AffaireDTO> page) {
        List<AffaireDTO> content = page.getContent();
        if (content.isEmpty()) {
            return page;
        }
        List<Long> ids = content.stream().map(AffaireDTO::getId).filter(Objects::nonNull).collect(Collectors.toList());
        Map<Long, boolean[]> perms = aclUtilService.resolvePermissionsBatch(OBJECT_TYPE, ids);
        for (AffaireDTO dto : content) {
            boolean[] flags = perms.get(dto.getId());
            if (flags != null) {
                dto.setCanRead(flags[0]);
                dto.setCanWrite(flags[1]);
            }
        }
        return page;
    }

    /**
     * Get all affaires by clientId.
     *
     * @param clientId the id of the client.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public List<AffaireDTO> findAffairesByClientId(Long clientId) {
        log.debug("Request to get Affaires by clientId : {}", clientId);
        return affaireRepository.findByClientId(clientId).stream().map(affaireMapper::toDto).collect(Collectors.toList());
    }

    /**
     * Get affaires filtered by statut with a free-text search (designation or numAffaire), paginated.
     *
     * @param statut   the statut to filter on.
     * @param search   the free text search term (can be null/empty).
     * @param pageable the pagination information.
     * @return a page of matching entities.
     */
    @Transactional(readOnly = true)
    public Page<AffaireDTO> findByStatutAndSearch(StatutAffaire statut, String search, Pageable pageable) {
        log.debug("Request to search Affaires by statut : {} and search : {}", statut, search);
        return findAccessibleByStatutAndSearchPage(statut, search, pageable).map(affaireMapper::toDto);
    }

    /**
     * Paginated minimalist Affaire options for WorkOrder selection, filtered by caller ACLs.
     */
    @Transactional(readOnly = true)
    public Page<AffaireWorkOrderDTO> findWorkOrderOptions(StatutAffaire statut, String search, Pageable pageable) {
        log.debug("Request to search AffaireWorkOrderDTO options by statut : {} and search : {}", statut, search);
        Page<Affaire> page = findAccessibleByStatutAndSearchPage(statut, search, pageable);
        List<AffaireWorkOrderDTO> dtos = toWorkOrderDtos(page.getContent());
        return new PageImpl<>(dtos, page.getPageable(), page.getTotalElements());
    }

    /**
     * Minimalist single Affaire view for WorkOrder form/detail, enforcing READ ACL.
     */
    @Transactional(readOnly = true)
    public Optional<AffaireWorkOrderDTO> findWorkOrderView(Long id) {
        log.debug("Request to get AffaireWorkOrderDTO view for id : {}", id);
        if (!aclUtilService.canRead(OBJECT_TYPE, id)) {
            throw new AccessDeniedException("Pas d'accès en lecture à l'affaire " + id);
        }
        return affaireRepository
            .findOneWithEagerRelationships(id)
            .map(Collections::singletonList)
            .map(this::toWorkOrderDtos)
            .filter(list -> !list.isEmpty())
            .map(list -> list.get(0));
    }

    /**
     * Batch minimalist Affaire views for WorkOrder list, filtered by caller ACLs.
     */
    @Transactional(readOnly = true)
    public List<AffaireWorkOrderDTO> findWorkOrderViewsByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> distinctIds = ids.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (distinctIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<Affaire> affaires;
        if (SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.ADMIN)) {
            affaires = affaireRepository.findByIdInWithClient(distinctIds);
        } else {
            List<Long> sidIds = aclUtilService.getCurrentUserSids().stream().map(AclSid::getId).collect(Collectors.toList());
            if (sidIds.isEmpty()) {
                return Collections.emptyList();
            }
            affaires = affaireRepository.findByIdInWithClientAccessible(distinctIds, sidIds);
        }
        return toWorkOrderDtos(affaires);
    }

    private Page<Affaire> findAccessibleByStatutAndSearchPage(StatutAffaire statut, String search, Pageable pageable) {
        if (SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.ADMIN)) {
            return affaireRepository.findByStatutAndSearch(statut, search, pageable);
        }
        List<Long> sidIds = aclUtilService.getCurrentUserSids().stream().map(AclSid::getId).collect(Collectors.toList());
        if (sidIds.isEmpty()) {
            return Page.empty(pageable);
        }
        return affaireRepository.findByStatutAndSearchAccessible(statut, search, sidIds, pageable);
    }

    private List<AffaireWorkOrderDTO> toWorkOrderDtos(List<Affaire> affaires) {
        if (affaires == null || affaires.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> affaireIds = affaires.stream().map(Affaire::getId).filter(Objects::nonNull).collect(Collectors.toList());
        Map<Long, List<Long>> adjSocieteIdsByAffaire = new LinkedHashMap<>();
        Set<Long> allSocieteIds = new LinkedHashSet<>();

        for (Affaire a : affaires) {
            if (a.getSocieteId() != null) {
                allSocieteIds.add(a.getSocieteId());
            }
        }
        if (!affaireIds.isEmpty()) {
            for (AffaireSocieteAdj adj : affaireSocieteAdjRepository.findByAffaireIdIn(affaireIds)) {
                if (adj.getAffaireId() != null && adj.getSocieteId() != null) {
                    adjSocieteIdsByAffaire.computeIfAbsent(adj.getAffaireId(), k -> new ArrayList<>()).add(adj.getSocieteId());
                    allSocieteIds.add(adj.getSocieteId());
                }
            }
        }

        Map<Long, Societe> societesById = allSocieteIds.isEmpty()
            ? Collections.emptyMap()
            : societeRepository.findAllByIdIn(allSocieteIds).stream().collect(Collectors.toMap(Societe::getId, s -> s));

        List<AffaireWorkOrderDTO> result = new ArrayList<>(affaires.size());
        for (Affaire affaire : affaires) {
            AffaireWorkOrderDTO dto = new AffaireWorkOrderDTO();
            dto.setId(affaire.getId());
            dto.setNumAffaire(affaire.getNumAffaire());
            dto.setIdentifiantUnique(affaire.getIdentifiantUnique());
            dto.setDesignationAffaire(affaire.getDesignationAffaire());
            dto.setStatut(affaire.getStatut());
            dto.setSocieteId(affaire.getSocieteId());
            if (affaire.getSocieteId() != null) {
                Societe principal = societesById.get(affaire.getSocieteId());
                if (principal != null) {
                    dto.setSocieteCode(principal.getIdentifiantUnique());
                    dto.setSocieteRaisonSociale(principal.getRaisonSociale());
                }
            }

            List<SocieteRefDTO> intermediaires = new ArrayList<>();
            Set<Long> seenIntermediaireIds = new LinkedHashSet<>();
            for (Long adjId : adjSocieteIdsByAffaire.getOrDefault(affaire.getId(), Collections.emptyList())) {
                if (Objects.equals(adjId, affaire.getSocieteId()) || !seenIntermediaireIds.add(adjId)) {
                    continue;
                }
                Societe adjSociete = societesById.get(adjId);
                intermediaires.add(
                    new SocieteRefDTO(
                        adjId,
                        adjSociete != null ? adjSociete.getIdentifiantUnique() : null,
                        adjSociete != null ? adjSociete.getRaisonSociale() : null
                    )
                );
            }
            dto.setSocietesIntermediaires(intermediaires);

            if (affaire.getClient() != null) {
                dto.setClientId(affaire.getClient().getId());
                dto.setClientRaisonSociale(affaire.getClient().getRaisonSociale());
            }
            dto.setClientCommande(affaire.getClientCommande());
            dto.setResponsableProjetId(affaire.getResponsableProjetId());
            dto.setCanRead(true);
            result.add(dto);
        }
        return result;
    }

    /**
     * Retourne id -> désignation pour une liste d'affaires (sans ACL : libellé seul).
     */
    @Transactional(readOnly = true)
    public java.util.Map<Long, String> findLabelsByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return java.util.Collections.emptyMap();
        }
        return affaireRepository
            .findLabelsByIds(ids)
            .stream()
            .collect(Collectors.toMap(row -> (Long) row[0], row -> row[1] == null ? "—" : (String) row[1]));
    }

    /**
     * Retourne les ids des affaires dont la désignation, l'identifiant unique
     * ou le numéro contient le terme recherché (plafonné à 200 résultats).
     */
    @Transactional(readOnly = true)
    public List<Long> findIdsBySearch(String search) {
        String term = search == null ? "" : search.trim();
        if (term.isEmpty()) {
            return List.of();
        }
        return affaireRepository.findIdsBySearch(term, PageRequest.of(0, 200));
    }

    /**
     * Get one affaire by id, with ACL permissions.
     * @return the entity.
     */

    private AffaireDTO withPermissions(AffaireDTO dto) {
        dto.setCanRead(aclUtilService.canRead(OBJECT_TYPE, dto.getId()));
        dto.setCanWrite(aclUtilService.canWrite(OBJECT_TYPE, dto.getId()));
        return dto;
    }

    @Transactional(readOnly = false)
    public Optional<AffaireDTO> findOne(Long id) {
        log.debug("Request to get Affaire : {}", id);

        if (!aclUtilService.canRead(OBJECT_TYPE, id)) {
            throw new AccessDeniedException("Pas d'accès en lecture à l'affaire " + id);
        }

        return affaireRepository.findOneWithEagerRelationships(id).map(affaireMapper::toDto).map(this::withPermissions);
    }

    /**
     * Delete the affaire by id.
     *
     * @param id the id of the entity.
     */
    public void delete(Long id) {
        log.debug("Request to delete Affaire : {}", id);
        assertWrite(id); // << ACL
        affaireRepository.deleteById(id);
        aclUtilService.deleteAcl(OBJECT_TYPE, id); // << ACL : nettoyage des droits
    }

    /**
     * Search affaires by clientId and designationAffaire (partial, case-insensitive).
     *
     * @param clientId the id of the client.
     * @param designation the search term.
     * @return the list of matching entities.
     */
    @Transactional(readOnly = true)
    public List<AffaireDTO> searchAffairesByClientIdAndDesignation(Long clientId, String designation) {
        log.debug("Request to search Affaires by clientId : {} and designation : {}", clientId, designation);
        return affaireRepository
            .findByClientIdAndDesignationAffaireContainingIgnoreCase(clientId, designation)
            .stream()
            .map(affaireMapper::toDto)
            .collect(Collectors.toList());
    }

    // << ACL : helper privé — lève une 403 si l'utilisateur courant n'a pas le droit WRITE
    private void assertWrite(Long id) {
        if (!aclUtilService.canWrite(OBJECT_TYPE, id)) {
            throw new AccessDeniedException("Pas d'accès en écriture à l'affaire " + id);
        }
    }
}
