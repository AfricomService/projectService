package com.gpm.project.service;

import com.gpm.project.domain.AclEntry;
import com.gpm.project.domain.AclSid;
import com.gpm.project.domain.ContactSociete;
import com.gpm.project.domain.Societe;
import com.gpm.project.domain.enumeration.AclPermission;
import com.gpm.project.repository.AclEntryRepository;
import com.gpm.project.repository.AclSidRepository;
import com.gpm.project.repository.ClientRepository;
import com.gpm.project.repository.ContactRepository;
import com.gpm.project.repository.ContactSocieteRepository;
import com.gpm.project.repository.SocieteRepository;
import com.gpm.project.security.AuthoritiesConstants;
import com.gpm.project.security.SecurityUtils;
import com.gpm.project.service.dto.AclDiagnosticSidsDTO;
import java.io.Serializable;
import java.util.*;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.acls.domain.BasePermission;
import org.springframework.security.acls.domain.ObjectIdentityImpl;
import org.springframework.security.acls.domain.PrincipalSid;
import org.springframework.security.acls.jdbc.JdbcMutableAclService;
import org.springframework.security.acls.model.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AclUtilService {

    public static final String SID_USER = "USER";
    public static final String SID_ROLE = "ROLE";
    public static final String SID_SOCIETE = "SOCIETE";
    public static final String SID_CLIENT = "CLIENT";

    private final AclEntryRepository aclEntryRepository;
    private final AclSidRepository aclSidRepository;
    private final ContactSocieteRepository contactSocieteRepository;
    private final SocieteRepository societeRepository;
    private final ContactRepository contactRepository;
    private final ClientRepository clientRepository;

    public AclUtilService(
        AclEntryRepository aclEntryRepository,
        AclSidRepository aclSidRepository,
        ContactSocieteRepository contactSocieteRepository,
        SocieteRepository societeRepository
    ) {
        this(aclEntryRepository, aclSidRepository, contactSocieteRepository, societeRepository, null, null);
    }

    @Autowired
    public AclUtilService(
        AclEntryRepository aclEntryRepository,
        AclSidRepository aclSidRepository,
        ContactSocieteRepository contactSocieteRepository,
        SocieteRepository societeRepository,
        ContactRepository contactRepository,
        ClientRepository clientRepository
    ) {
        this.aclEntryRepository = aclEntryRepository;
        this.aclSidRepository = aclSidRepository;
        this.contactSocieteRepository = contactSocieteRepository;
        this.societeRepository = societeRepository;
        this.contactRepository = contactRepository;
        this.clientRepository = clientRepository;
    }

    // ---------------------------------------------------------------------
    // SID management
    // ---------------------------------------------------------------------

    /** Get an existing SID or create it. */
    public AclSid getOrCreateSid(String sidType, String sidValue) {
        String normalizedValue = normalizeSidValue(sidType, sidValue);
        if (normalizedValue == null) {
            throw new IllegalArgumentException("SID value must not be null or blank for type " + sidType);
        }
        return aclSidRepository
            .findBySidTypeAndSidValue(sidType, normalizedValue)
            .orElseGet(() -> {
                AclSid sid = new AclSid();
                sid.setSidType(sidType);
                sid.setSidValue(normalizedValue);
                sid.setSidKey(sidType + ":" + normalizedValue);
                return aclSidRepository.save(sid);
            });
    }

    /** All SIDs that represent the current user: USER sid + dynamic SOCIETE SIDs for all assigned societies. */
    @Transactional(readOnly = true)
    public List<AclSid> getCurrentUserSids() {
        Optional<String> loginOpt = SecurityUtils.getCurrentUserLogin().map(String::trim).filter(s -> !s.isEmpty());
        if (loginOpt.isEmpty()) {
            return Collections.emptyList();
        }
        String rawLogin = loginOpt.get();
        String normalizedLogin = rawLogin.toLowerCase(Locale.ROOT);

        Map<Long, AclSid> sidsById = new LinkedHashMap<>();
        Set<String> userValues = new LinkedHashSet<>();
        userValues.add(normalizedLogin);
        userValues.add(rawLogin);
        aclSidRepository.findBySidTypeAndSidValueIn(SID_USER, userValues).forEach(sid -> sidsById.put(sid.getId(), sid));

        Set<String> societeCodes = resolveSocieteCodesForLogin(rawLogin);
        if (!societeCodes.isEmpty()) {
            aclSidRepository.findBySidTypeAndSidValueIn(SID_SOCIETE, societeCodes).forEach(sid -> sidsById.put(sid.getId(), sid));
        }

        Set<String> clientCodes = resolveClientCodesForLogin(rawLogin);
        if (!clientCodes.isEmpty()) {
            aclSidRepository.findBySidTypeAndSidValueIn(SID_CLIENT, clientCodes).forEach(sid -> sidsById.put(sid.getId(), sid));
        }

        return new ArrayList<>(sidsById.values());
    }

    /**
     * Resolves diagnostic SID details for the currently authenticated user without mutating any state.
     */
    @Transactional(readOnly = true)
    public AclDiagnosticSidsDTO diagnoseCurrentUserSids() {
        AclDiagnosticSidsDTO dto = new AclDiagnosticSidsDTO();
        dto.setTokenAuthorities(SecurityUtils.getCurrentUserAuthorities());

        Optional<String> loginOpt = SecurityUtils.getCurrentUserLogin().map(String::trim).filter(s -> !s.isEmpty());
        if (loginOpt.isEmpty()) {
            dto.setStatus("UNAUTHENTICATED");
            dto.setMessage("Aucun utilisateur authentifié.");
            dto.setWarnings(List.of("Aucun login trouvé dans le contexte de sécurité."));
            return dto;
        }

        String rawLogin = loginOpt.get();
        String normalizedLogin = rawLogin.toLowerCase(Locale.ROOT);
        dto.setLogin(rawLogin);
        dto.setPrincipalSid(normalizedLogin);

        List<String> warnings = new ArrayList<>();
        List<String> societeCodes = resolveSocieteCodesForLogin(rawLogin).stream().sorted().collect(Collectors.toList());
        List<String> clientCodes = resolveClientCodesForLogin(rawLogin).stream().sorted().collect(Collectors.toList());
        dto.setSocieteSids(societeCodes);
        dto.setClientSids(clientCodes);

        Set<String> existingSocieteSidsInDb = societeCodes.isEmpty()
            ? Collections.emptySet()
            : aclSidRepository
                .findBySidTypeAndSidValueIn(SID_SOCIETE, societeCodes)
                .stream()
                .map(AclSid::getSidValue)
                .collect(Collectors.toSet());

        Set<String> existingClientSidsInDb = clientCodes.isEmpty()
            ? Collections.emptySet()
            : aclSidRepository
                .findBySidTypeAndSidValueIn(SID_CLIENT, clientCodes)
                .stream()
                .map(AclSid::getSidValue)
                .collect(Collectors.toSet());

        List<String> effectiveSids = new ArrayList<>();
        effectiveSids.add(SID_USER + ":" + normalizedLogin);
        for (String code : societeCodes) {
            String key = SID_SOCIETE + ":" + code;
            effectiveSids.add(key);
            if (!existingSocieteSidsInDb.contains(code)) {
                warnings.add("SID société '" + key + "' absent de acl_sid (aucune affaire associée).");
            }
        }
        for (String code : clientCodes) {
            String key = SID_CLIENT + ":" + code;
            effectiveSids.add(key);
            if (!existingClientSidsInDb.contains(code)) {
                warnings.add("SID client '" + key + "' absent de acl_sid.");
            }
        }
        if (societeCodes.isEmpty() && clientCodes.isEmpty()) {
            warnings.add("Aucun ContactSociete ni Contact client rattaché au login '" + rawLogin + "'.");
        }

        dto.setEffectiveSids(effectiveSids);
        dto.setWarnings(warnings);
        dto.setStatus(warnings.isEmpty() ? "OK" : "WARNING");
        dto.setMessage(warnings.isEmpty() ? "SIDs résolus." : "SIDs résolus avec avertissements.");
        return dto;
    }

    @Transactional(readOnly = true)
    public Set<String> resolveClientCodesForLogin(String login) {
        if (login == null || login.isBlank()) {
            return Collections.emptySet();
        }
        Set<String> codes = new LinkedHashSet<>();
        if (contactRepository != null) {
            contactRepository
                .findClientIdentifiantsByContactLogin(login)
                .stream()
                .filter(Objects::nonNull)
                .map(code -> code.trim().toLowerCase(Locale.ROOT))
                .filter(code -> !code.isEmpty())
                .forEach(codes::add);
        }
        if (clientRepository != null) {
            clientRepository
                .findIdentifiantsByLogin(login)
                .stream()
                .filter(Objects::nonNull)
                .map(code -> code.trim().toLowerCase(Locale.ROOT))
                .filter(code -> !code.isEmpty())
                .forEach(codes::add);
        }
        return codes;
    }

    private Set<String> resolveSocieteCodesForLogin(String login) {
        Set<Long> societeIds = contactSocieteRepository
            .findByMatriculeNormalized(login)
            .stream()
            .map(ContactSociete::getSocieteId)
            .filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        if (societeIds.isEmpty()) {
            return Collections.emptySet();
        }
        return societeRepository
            .findAllByIdIn(societeIds)
            .stream()
            .map(Societe::getIdentifiantUnique)
            .filter(Objects::nonNull)
            .map(code -> code.trim().toLowerCase(Locale.ROOT))
            .filter(code -> !code.isEmpty())
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private String normalizeSidValue(String sidType, String sidValue) {
        if (sidValue == null) {
            return null;
        }
        String trimmed = sidValue.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (SID_USER.equals(sidType) || SID_SOCIETE.equals(sidType) || SID_CLIENT.equals(sidType)) {
            return trimmed.toLowerCase(Locale.ROOT);
        }
        return trimmed;
    }

    // ---------------------------------------------------------------------
    // GRANT
    // ---------------------------------------------------------------------

    /** Grant (or update) a permission for a sid on an object. */
    public AclEntry grantPermission(String objectType, Long objectId, String sidType, String sidValue, AclPermission permission) {
        AclSid sid = getOrCreateSid(sidType, sidValue);

        AclEntry entry = aclEntryRepository
            .findByObjectTypeAndObjectIdAndSidId(objectType, objectId, sid.getId())
            .orElseGet(() -> {
                AclEntry e = new AclEntry();
                e.setObjectType(objectType);
                e.setObjectId(objectId);
                e.setSidId(sid.getId());
                e.setCanRead(false);
                e.setCanWrite(false);
                return e;
            });

        applyPermission(entry, permission, true);
        return aclEntryRepository.save(entry);
    }

    public AclEntry grantToUser(String objectType, Long objectId, String login, AclPermission permission) {
        return grantPermission(objectType, objectId, SID_USER, login, permission);
    }

    public AclEntry grantToRole(String objectType, Long objectId, String role, AclPermission permission) {
        return grantPermission(objectType, objectId, SID_ROLE, role, permission);
    }

    public AclEntry grantToSociete(String objectType, Long objectId, String societeCode, AclPermission permission) {
        return grantPermission(objectType, objectId, SID_SOCIETE, societeCode, permission);
    }

    public AclEntry grantToClient(String objectType, Long objectId, String clientCode, AclPermission permission) {
        return grantPermission(objectType, objectId, SID_CLIENT, clientCode, permission);
    }

    /**
     * Synchronizes society-level READ permissions on an object with the active company codes
     * (e.g. principal society + intermediate societies). Stale SOCIETE SIDs are removed.
     */
    public void syncSocieteReadPermissions(String objectType, Long objectId, Collection<String> activeSocieteCodes) {
        syncReadPermissionsForSidType(objectType, objectId, SID_SOCIETE, activeSocieteCodes);
    }

    /**
     * Synchronizes client-level READ permissions on an object with the active client codes
     * (e.g. demandeur + finale). Stale CLIENT SIDs are removed.
     */
    public void syncClientReadPermissions(String objectType, Long objectId, Collection<String> activeClientCodes) {
        syncReadPermissionsForSidType(objectType, objectId, SID_CLIENT, activeClientCodes);
    }

    private void syncReadPermissionsForSidType(String objectType, Long objectId, String sidType, Collection<String> activeCodes) {
        Set<String> normalizedCodes = activeCodes == null
            ? Collections.emptySet()
            : activeCodes
                .stream()
                .filter(Objects::nonNull)
                .map(code -> code.trim().toLowerCase(Locale.ROOT))
                .filter(code -> !code.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<AclEntry> existingEntries = aclEntryRepository.findByObjectTypeAndObjectId(objectType, objectId);
        List<Long> existingSidIds = existingEntries.stream().map(AclEntry::getSidId).distinct().collect(Collectors.toList());
        Map<Long, AclSid> sidsById = existingSidIds.isEmpty()
            ? Collections.emptyMap()
            : aclSidRepository.findByIdIn(existingSidIds).stream().collect(Collectors.toMap(AclSid::getId, s -> s));

        Set<String> alreadyReadableCodes = new HashSet<>();
        for (AclEntry entry : existingEntries) {
            AclSid sid = sidsById.get(entry.getSidId());
            if (sid == null || !sidType.equals(sid.getSidType())) {
                continue;
            }
            String code = sid.getSidValue();
            if (!normalizedCodes.contains(code)) {
                aclEntryRepository.delete(entry);
            } else if (Boolean.TRUE.equals(entry.getCanRead())) {
                alreadyReadableCodes.add(code);
            }
        }

        for (String code : normalizedCodes) {
            if (!alreadyReadableCodes.contains(code)) {
                grantPermission(objectType, objectId, sidType, code, AclPermission.READ);
            }
        }
    }

    /** Grant full access (read + write) — typically used for the creator/owner. */
    public AclEntry grantOwner(String objectType, Long objectId, String login) {
        AclEntry entry = grantToUser(objectType, objectId, login, AclPermission.READ);
        applyPermission(entry, AclPermission.WRITE, true);
        return aclEntryRepository.save(entry);
    }

    // ---------------------------------------------------------------------
    // REVOKE
    // ---------------------------------------------------------------------

    /** Revoke one permission. If no permission remains, the entry is deleted. */
    public void revokePermission(String objectType, Long objectId, String sidType, String sidValue, AclPermission permission) {
        String normalizedValue = normalizeSidValue(sidType, sidValue);
        if (normalizedValue == null) {
            return;
        }
        aclSidRepository
            .findBySidTypeAndSidValue(sidType, normalizedValue)
            .ifPresent(sid ->
                aclEntryRepository
                    .findByObjectTypeAndObjectIdAndSidId(objectType, objectId, sid.getId())
                    .ifPresent(entry -> {
                        applyPermission(entry, permission, false);
                        if (!Boolean.TRUE.equals(entry.getCanRead()) && !Boolean.TRUE.equals(entry.getCanWrite())) {
                            aclEntryRepository.delete(entry);
                        } else {
                            aclEntryRepository.save(entry);
                        }
                    })
            );
    }

    /** Remove every permission entry a sid has on an object. */
    public void revokeAllForSid(String objectType, Long objectId, String sidType, String sidValue) {
        String normalizedValue = normalizeSidValue(sidType, sidValue);
        if (normalizedValue == null) {
            return;
        }
        aclSidRepository
            .findBySidTypeAndSidValue(sidType, normalizedValue)
            .ifPresent(sid ->
                aclEntryRepository
                    .findByObjectTypeAndObjectIdAndSidId(objectType, objectId, sid.getId())
                    .ifPresent(aclEntryRepository::delete)
            );
    }

    /** Delete the whole ACL of an object — call this when the object itself is deleted. */
    public void deleteAcl(String objectType, Long objectId) {
        aclEntryRepository.deleteByObjectTypeAndObjectId(objectType, objectId);
    }

    // ---------------------------------------------------------------------
    // CHECK
    // ---------------------------------------------------------------------

    /** Does the CURRENT user have this permission on this object? (USER sid + SOCIETE sids + ROLE_ADMIN bypass) */
    @Transactional(readOnly = true)
    public boolean hasPermission(String objectType, Long objectId, AclPermission permission) {
        if (SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.ADMIN)) {
            return true;
        }
        List<Long> sidIds = getCurrentUserSids().stream().map(AclSid::getId).collect(Collectors.toList());
        if (sidIds.isEmpty()) return false;

        return aclEntryRepository
            .findByObjectTypeAndObjectId(objectType, objectId)
            .stream()
            .filter(e -> sidIds.contains(e.getSidId()))
            .anyMatch(e -> checkPermission(e, permission));
    }

    /** Does a SPECIFIC login (plus its roles and societies) have this permission? Useful for admin screens. */
    @Transactional(readOnly = true)
    public boolean hasPermission(String objectType, Long objectId, AclPermission permission, String login, Collection<String> roles) {
        List<Long> sidIds = new ArrayList<>();
        String normalizedLogin = normalizeSidValue(SID_USER, login);
        if (normalizedLogin != null) {
            aclSidRepository.findBySidTypeAndSidValue(SID_USER, normalizedLogin).map(AclSid::getId).ifPresent(sidIds::add);
            Set<String> societeCodes = resolveSocieteCodesForLogin(normalizedLogin);
            if (!societeCodes.isEmpty()) {
                aclSidRepository.findBySidTypeAndSidValueIn(SID_SOCIETE, societeCodes).stream().map(AclSid::getId).forEach(sidIds::add);
            }
            Set<String> clientCodes = resolveClientCodesForLogin(normalizedLogin);
            if (!clientCodes.isEmpty()) {
                aclSidRepository.findBySidTypeAndSidValueIn(SID_CLIENT, clientCodes).stream().map(AclSid::getId).forEach(sidIds::add);
            }
        }
        if (roles != null) {
            for (String role : roles) {
                aclSidRepository.findBySidTypeAndSidValue(SID_ROLE, role).map(AclSid::getId).ifPresent(sidIds::add);
            }
        }
        if (sidIds.isEmpty()) {
            return false;
        }
        return aclEntryRepository
            .findByObjectTypeAndObjectId(objectType, objectId)
            .stream()
            .filter(e -> sidIds.contains(e.getSidId()))
            .anyMatch(e -> checkPermission(e, permission));
    }

    public boolean canRead(String objectType, Long objectId) {
        return hasPermission(objectType, objectId, AclPermission.READ);
    }

    public boolean canWrite(String objectType, Long objectId) {
        return hasPermission(objectType, objectId, AclPermission.WRITE);
    }

    /**
     * Batch-resolves [canRead, canWrite] flags for the given object IDs in at most two queries.
     */
    @Transactional(readOnly = true)
    public Map<Long, boolean[]> resolvePermissionsBatch(String objectType, Collection<Long> objectIds) {
        if (objectIds == null || objectIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, boolean[]> result = new LinkedHashMap<>();
        boolean isAdmin = SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.ADMIN);
        for (Long id : objectIds) {
            if (id != null) {
                result.put(id, new boolean[] { isAdmin, isAdmin });
            }
        }
        if (isAdmin || result.isEmpty()) {
            return result;
        }

        List<Long> sidIds = getCurrentUserSids().stream().map(AclSid::getId).collect(Collectors.toList());
        if (sidIds.isEmpty()) {
            return result;
        }

        for (AclEntry entry : aclEntryRepository.findByObjectTypeAndObjectIdInAndSidIdIn(objectType, result.keySet(), sidIds)) {
            boolean[] flags = result.get(entry.getObjectId());
            if (flags == null) {
                continue;
            }
            boolean write = Boolean.TRUE.equals(entry.getCanWrite());
            boolean read = Boolean.TRUE.equals(entry.getCanRead()) || write;
            if (read) {
                flags[0] = true;
            }
            if (write) {
                flags[1] = true;
            }
        }
        return result;
    }

    // ---------------------------------------------------------------------
    // READ / LIST
    // ---------------------------------------------------------------------

    /** Full ACL of one object (for a "permissions" tab in the UI). */
    @Transactional(readOnly = true)
    public List<AclEntry> getAcl(String objectType, Long objectId) {
        return aclEntryRepository.findByObjectTypeAndObjectId(objectType, objectId);
    }

    /**
     * IDs of all objects of a type the current user can access with the given permission.
     * Use this to filter list endpoints (join in the service or pass to a repository IN query).
     */
    @Transactional(readOnly = true)
    public Set<Long> getAccessibleObjectIds(String objectType, AclPermission permission) {
        List<Long> sidIds = getCurrentUserSids().stream().map(AclSid::getId).collect(Collectors.toList());
        if (sidIds.isEmpty()) return Collections.emptySet();

        return aclEntryRepository
            .findByObjectTypeAndSidIdIn(objectType, sidIds)
            .stream()
            .filter(e -> checkPermission(e, permission))
            .map(AclEntry::getObjectId)
            .collect(Collectors.toSet());
    }

    /** Copy the ACL when duplicating an object. */
    public void copyAcl(String objectType, Long sourceId, Long targetId) {
        aclEntryRepository
            .findByObjectTypeAndObjectId(objectType, sourceId)
            .forEach(e -> {
                AclEntry copy = new AclEntry();
                copy.setObjectType(objectType);
                copy.setObjectId(targetId);
                copy.setSidId(e.getSidId());
                copy.setCanRead(e.getCanRead());
                copy.setCanWrite(e.getCanWrite());
                aclEntryRepository.save(copy);
            });
    }

    /** Downgrade every entry of an object to READ only (removes all WRITE rights). */
    public void makeReadOnlyForAll(String objectType, Long objectId) {
        aclEntryRepository
            .findByObjectTypeAndObjectId(objectType, objectId)
            .forEach(e -> {
                e.setCanRead(true);
                e.setCanWrite(false);
                aclEntryRepository.save(e);
            });
    }

    // ---------------------------------------------------------------------
    // internals
    // ---------------------------------------------------------------------

    private void applyPermission(AclEntry entry, AclPermission permission, boolean value) {
        switch (permission) {
            case READ -> entry.setCanRead(value);
            case WRITE -> entry.setCanWrite(value);
        }
    }

    private boolean checkPermission(AclEntry entry, AclPermission permission) {
        // WRITE implies READ, like in classic ACLs
        return switch (permission) {
            case READ -> Boolean.TRUE.equals(entry.getCanRead()) || Boolean.TRUE.equals(entry.getCanWrite());
            case WRITE -> Boolean.TRUE.equals(entry.getCanWrite());
        };
    }
}
