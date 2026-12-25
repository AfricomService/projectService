package com.gpm.project.service;

import com.gpm.project.domain.Agence;
import com.gpm.project.domain.ContactSociete;
import com.gpm.project.domain.RoleContactSociete;
import com.gpm.project.domain.UserAuthSociete;
import com.gpm.project.repository.AgenceRepository;
import com.gpm.project.repository.ContactSocieteRepository;
import com.gpm.project.repository.RoleContactSocieteRepository;
import com.gpm.project.repository.UserAuthSocieteRepository;
import com.gpm.project.service.dto.ContactSocieteDTO;
import com.gpm.project.service.dto.UserAuthSocieteDTO;
import com.gpm.project.service.mapper.ContactSocieteMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service Implementation for managing {@link ContactSociete}.
 */
@Service
@Transactional
public class ContactSocieteService {

    private final Logger log = LoggerFactory.getLogger(ContactSocieteService.class);

    private final ContactSocieteRepository contactSocieteRepository;

    private final ContactSocieteMapper contactSocieteMapper;

    private final UserAuthSocieteService userAuthSocieteService;

    private final UserAuthSocieteRepository userAuthSocieteRepository;

    private final RoleContactSocieteRepository roleContactSocieteRepository;

    private final AgenceRepository agenceRepository;

    private final KeycloakAdminService keycloakAdminService;

    public ContactSocieteService(
        ContactSocieteRepository contactSocieteRepository,
        ContactSocieteMapper contactSocieteMapper,
        UserAuthSocieteService userAuthSocieteService,
        UserAuthSocieteRepository userAuthSocieteRepository,
        RoleContactSocieteRepository roleContactSocieteRepository,
        AgenceRepository agenceRepository,
        KeycloakAdminService keycloakAdminService
    ) {
        this.contactSocieteRepository = contactSocieteRepository;
        this.contactSocieteMapper = contactSocieteMapper;
        this.userAuthSocieteService = userAuthSocieteService;
        this.userAuthSocieteRepository = userAuthSocieteRepository;
        this.roleContactSocieteRepository = roleContactSocieteRepository;
        this.agenceRepository = agenceRepository;
        this.keycloakAdminService = keycloakAdminService;
    }

    public List<ContactSocieteDTO> findAllBySocieteId(Long societeId) {
        log.debug("Request to get all ContactSocietes by SocieteId: {}", societeId);
        List<ContactSociete> contactSocietes = contactSocieteRepository.findAllBySocieteIdOrderByIdDesc(societeId);
        return contactSocieteMapper.toDto(contactSocietes);
    }

    public ContactSocieteDTO save(ContactSocieteDTO contactSocieteDTO) {
        log.debug("Request to save ContactSociete : {}", contactSocieteDTO);
        ContactSociete contactSociete = contactSocieteMapper.toEntity(contactSocieteDTO);
        contactSociete = contactSocieteRepository.save(contactSociete);
        return contactSocieteMapper.toDto(contactSociete);
    }

    /**
     * Update a contactSociete.
     *
     * @param contactSocieteDTO the entity to save.
     * @return the persisted entity.
     */
    public ContactSocieteDTO update(ContactSocieteDTO contactSocieteDTO) {
        log.debug("Request to update ContactSociete : {}", contactSocieteDTO);
        ContactSociete contactSociete = contactSocieteMapper.toEntity(contactSocieteDTO);
        contactSociete = contactSocieteRepository.save(contactSociete);
        return contactSocieteMapper.toDto(contactSociete);
    }

    /**
     * Partially update a contactSociete.
     *
     * @param contactSocieteDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Optional<ContactSocieteDTO> partialUpdate(ContactSocieteDTO contactSocieteDTO) {
        log.debug("Request to partially update ContactSociete : {}", contactSocieteDTO);

        return contactSocieteRepository
            .findById(contactSocieteDTO.getId())
            .map(existingContactSociete -> {
                contactSocieteMapper.partialUpdate(existingContactSociete, contactSocieteDTO);

                return existingContactSociete;
            })
            .map(contactSocieteRepository::save)
            .map(contactSocieteMapper::toDto);
    }

    /**
     * Get all the contactSocietes.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Page<ContactSocieteDTO> findAll(Pageable pageable) {
        log.debug("Request to get all ContactSocietes");
        return contactSocieteRepository.findAll(pageable).map(contactSocieteMapper::toDto);
    }

    /**
     * Get one contactSociete by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Optional<ContactSocieteDTO> findOne(Long id) {
        log.debug("Request to get ContactSociete : {}", id);
        return contactSocieteRepository.findById(id).map(contactSocieteMapper::toDto);
    }

    /**
     * Delete the contactSociete by id.
     *
     * @param id the id of the entity.
     */
    public void delete(Long id) {
        log.debug("Request to delete ContactSociete : {}", id);
        contactSocieteRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<ContactSocieteDTO> search(Long societeId, String nomPrenom, String matricule) {
        log.debug("Request to search ContactSocietes : societeId={}, nomPrenom={}, matricule={}", societeId, nomPrenom, matricule);
        return contactSocieteRepository
            .search(societeId, nomPrenom, matricule)
            .stream()
            .map(contactSocieteMapper::toDto)
            .collect(Collectors.toList());
    }

    /**
     * Recherche avancée : texte (nom/prénom ou matricule) + rôles + agences.
     */
    @Transactional(readOnly = true)
    public List<ContactSocieteDTO> searchAdvanced(Long societeId, String term, List<Long> roleIds, List<Long> agenceIds) {
        log.debug("Request to advanced search ContactSocietes : societeId={}, term={}, roleIds={}, agenceIds={}", societeId, term, roleIds, agenceIds);

        String normalizedTerm = term == null ? "" : term.trim();
        boolean filterRole = roleIds != null && !roleIds.isEmpty();
        boolean filterAgence = agenceIds != null && !agenceIds.isEmpty();

        return contactSocieteRepository
            .searchAdvanced(
                societeId,
                normalizedTerm,
                filterRole,
                filterRole ? roleIds : List.of(-1L),
                filterAgence,
                filterAgence ? agenceIds : List.of(-1L)
            )
            .stream()
            .map(contactSocieteMapper::toDto)
            .collect(Collectors.toList());
    }

    /**
     * Export Excel des contacts d'une société (respecte la recherche et les filtres rôle/agence).
     */
    @Transactional(readOnly = true)
    public byte[] exportToExcel(Long societeId, String term, List<Long> roleIds, List<Long> agenceIds) throws IOException {
        log.debug("Request to export ContactSocietes to Excel : societeId={}, term={}, roleIds={}, agenceIds={}", societeId, term, roleIds, agenceIds);

        List<ContactSocieteDTO> contacts = searchAdvanced(societeId, term, roleIds, agenceIds);
        List<Long> contactIds = contacts.stream().map(ContactSocieteDTO::getId).collect(Collectors.toList());

        // ── Libellés des agences ──
        List<Long> contactAgenceIds = contacts
            .stream()
            .map(ContactSocieteDTO::getAgenceId)
            .filter(Objects::nonNull)
            .distinct()
            .collect(Collectors.toList());
        Map<Long, String> agenceLabels = agenceRepository
            .findAllById(contactAgenceIds)
            .stream()
            .collect(Collectors.toMap(Agence::getId, a -> a.getDesignation() != null ? a.getDesignation() : "", (a, b) -> a));

        // ── Libellés des rôles par contact ──
        Map<Long, String> roleLabels = roleContactSocieteRepository
            .findAll()
            .stream()
            .collect(Collectors.toMap(RoleContactSociete::getId, r -> r.getLabel() != null ? r.getLabel() : "", (a, b) -> a));

        Map<Long, String> rolesByContact = contactIds.isEmpty()
            ? Map.of()
            : userAuthSocieteRepository
            .findAllByContactSocieteIdInAndSocieteId(contactIds, societeId)
            .stream()
            .collect(
                Collectors.groupingBy(
                    UserAuthSociete::getContactSocieteId,
                    Collectors.mapping(u -> roleLabels.getOrDefault(u.getRoleContactSocieteId(), ""), Collectors.joining(", "))
                )
            );

        // ── Statut réel des comptes (source : Keycloak) ──
        Map<String, String> keycloakStatuses = fetchKeycloakStatusesSafely();

        String[] headers = { "Matricule", "Nom & Prénom", "Email", "Téléphone", "CIN", "Agence", "Rôles", "Statut compte" };

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Contacts");

            // ── Style en-tête ──
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.ROYAL_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            applyBorders(headerStyle);

            CellStyle bodyStyle = workbook.createCellStyle();
            applyBorders(bodyStyle);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            // ── Lignes ──
            int rowIdx = 1;
            for (ContactSocieteDTO c : contacts) {
                Row row = sheet.createRow(rowIdx++);
                String[] values = {
                    nvl(c.getMatricule()),
                    nvl(c.getNomPrenom()),
                    nvl(c.getEmail()),
                    nvl(c.getNumTel()),
                    nvl(c.getCin()),
                    c.getAgenceId() != null ? agenceLabels.getOrDefault(c.getAgenceId(), "") : "",
                    rolesByContact.getOrDefault(c.getId(), ""),
                    statutCompteLabel(resolveAccountStatus(c, keycloakStatuses)),
                };
                for (int i = 0; i < values.length; i++) {
                    Cell cell = row.createCell(i);
                    cell.setCellValue(values[i]);
                    cell.setCellStyle(bodyStyle);
                }
            }

            // ── Mise en forme ──
            sheet.createFreezePane(0, 1);
            sheet.setAutoFilter(new CellRangeAddress(0, Math.max(rowIdx - 1, 0), 0, headers.length - 1));
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
                sheet.setColumnWidth(i, Math.min(sheet.getColumnWidth(i) + 512, 15000));
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private void applyBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private String nvl(String value) {
        return value != null ? value : "";
    }

    /**
     * Récupère les statuts depuis Keycloak ; retourne null si Keycloak est injoignable
     * (on retombera alors sur la valeur stockée en base).
     */
    private Map<String, String> fetchKeycloakStatusesSafely() {
        try {
            return keycloakAdminService.fetchAccountStatusByUsername();
        } catch (Exception e) {
            log.warn("Keycloak injoignable, statut des comptes lu depuis la base : {}", e.getMessage());
            return null;
        }
    }

    private String resolveAccountStatus(ContactSocieteDTO contact, Map<String, String> keycloakStatuses) {
        if (keycloakStatuses == null) {
            return contact.getStatusCompteKeycloak(); // fallback base
        }
        String matricule = contact.getMatricule();
        if (matricule == null || matricule.isBlank()) {
            return null;
        }
        return keycloakStatuses.get(matricule.trim().toLowerCase(Locale.ROOT));
    }

    private String statutCompteLabel(String status) {
        if (status == null) {
            return "Aucun compte";
        }
        switch (status) {
            case "ACTIF":
                return "Actif";
            case "EN_COURS":
                return "En cours";
            case "DESACTIVE":
                return "Désactivé";
            default:
                return status;
        }
    }

    /**
     * Get all ContactSocietes having a given role (via UserAuthSociete), ex: "MANAGER".
     *
     * @param roleCode the code of the role to filter by.
     * @return the list of matching ContactSocieteDTO.
     */
    @Transactional(readOnly = true)
    public List<ContactSocieteDTO> findAllByRoleCode(String roleCode, Long societeId) {
        log.debug("Request to get all ContactSocietes by role code : {} and societeId : {}", roleCode, societeId);
        return findAllByRoleCodesAndSocietes(List.of(roleCode), societeId != null ? List.of(societeId) : null);
    }

    @Transactional(readOnly = true)
    public List<ContactSocieteDTO> findAllByRoleCodesAndSocietes(List<String> roleCodes, List<Long> societeIds) {
        log.debug("Request to get ContactSocietes by roleCodes : {} and societeIds : {}", roleCodes, societeIds);
        if (roleCodes == null || roleCodes.isEmpty()) {
            return List.of();
        }
        List<ContactSociete> contacts = (societeIds != null && !societeIds.isEmpty())
            ? contactSocieteRepository.findAllByRoleCodesAndSocieteIdIn(roleCodes, societeIds)
            : contactSocieteRepository.findAllByRoleCodes(roleCodes);
        return contacts.stream().map(contactSocieteMapper::toDto).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ContactSocieteDTO> findAllByIds(List<Long> ids) {
        log.debug("Request to get ContactSocietes by ids : {}", ids);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return contactSocieteRepository.findAllById(ids).stream().map(contactSocieteMapper::toDto).collect(Collectors.toList());
    }

    public String getMatriculeByContactSocieteId(Long contactSocieteId) {
        return contactSocieteRepository.findById(contactSocieteId).map(ContactSociete::getMatricule).orElse(null);
    }

    public List<String> getMatriculesByContactSocieteIds(List<Long> contactSocieteIds) {
        return contactSocieteRepository
            .findAllById(contactSocieteIds)
            .stream()
            .map(ContactSociete::getMatricule)
            .collect(Collectors.toList());
    }
}
