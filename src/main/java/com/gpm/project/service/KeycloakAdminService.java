package com.gpm.project.service;

import com.gpm.project.config.KeycloakAdminProperties;
import com.gpm.project.service.dto.ContactDTO;
import java.net.URI;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class KeycloakAdminService {

    private final Logger log = LoggerFactory.getLogger(KeycloakAdminService.class);

    private final KeycloakAdminProperties properties;
    private final Environment env;
    private RestTemplate restTemplate = new RestTemplate();

    public KeycloakAdminService(KeycloakAdminProperties properties, Environment env) {
        this.properties = properties;
        this.env = env;
    }

    void setRestTemplate(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    private String resolveIssuerUri() {
        if (env == null) {
            return null;
        }
        String clientIssuer = trimToNull(env.getProperty("spring.security.oauth2.client.provider.oidc.issuer-uri"));
        if (clientIssuer != null) {
            return clientIssuer;
        }
        return trimToNull(env.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri"));
    }

    private String resolveServerUrl() {
        String configured = trimToNull(properties.getServerUrl());
        if (configured != null) {
            return configured.replaceAll("/+$", "");
        }
        String issuerUri = resolveIssuerUri();
        if (issuerUri != null) {
            int realmsIdx = issuerUri.indexOf("/realms/");
            if (realmsIdx > 0) {
                return issuerUri.substring(0, realmsIdx).replaceAll("/+$", "");
            }
        }
        throw new IllegalStateException("Configuration Keycloak manquante : 'keycloak-admin.server-url' (ou 'issuer-uri') non définie");
    }

    private String resolveRealm() {
        String configured = trimToNull(properties.getRealm());
        if (configured != null) {
            return configured;
        }
        String issuerUri = resolveIssuerUri();
        if (issuerUri != null) {
            int realmsIdx = issuerUri.indexOf("/realms/");
            if (realmsIdx >= 0) {
                String after = issuerUri.substring(realmsIdx + "/realms/".length()).replaceAll("/+$", "");
                int slashIdx = after.indexOf('/');
                String realm = slashIdx >= 0 ? after.substring(0, slashIdx) : after;
                if (!realm.isBlank()) {
                    return realm;
                }
            }
        }
        throw new IllegalStateException("Configuration Keycloak manquante : 'keycloak-admin.realm' (ou 'issuer-uri') non définie");
    }

    private String resolveClientId() {
        String configured = trimToNull(properties.getClientId());
        if (configured != null) {
            return configured;
        }
        String fallback = trimToNull(env != null ? env.getProperty("spring.security.oauth2.client.registration.oidc.client-id") : null);
        if (fallback != null) {
            return fallback;
        }
        throw new IllegalStateException("Configuration Keycloak manquante : 'keycloak-admin.client-id' non définie");
    }

    private String resolveClientSecret() {
        String configured = trimToNull(properties.getClientSecret());
        if (configured != null) {
            return configured;
        }
        String fallback = trimToNull(
            env != null ? env.getProperty("spring.security.oauth2.client.registration.oidc.client-secret") : null
        );
        if (fallback != null) {
            return fallback;
        }
        throw new IllegalStateException("Configuration Keycloak manquante : 'keycloak-admin.client-secret' non définie");
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String getAdminToken() {
        String tokenUri = resolveServerUrl() + "/realms/" + resolveRealm() + "/protocol/openid-connect/token";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "client_credentials");
        body.add("client_id", resolveClientId());
        body.add("client_secret", resolveClientSecret());

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(tokenUri, request, Map.class);
            return (String) response.getBody().get("access_token");
        } catch (HttpClientErrorException.Unauthorized e) {
            throw new IllegalStateException(
                "Impossible de s'authentifier auprès de Keycloak (client_id/client_secret invalide ou service account désactivé)"
            );
        }
    }

    /**
     * Récupère un token "service account" (client_credentials) réutilisable pour les
     * appels machine-à-machine (ex: appels Feign lancés depuis un thread @Scheduled,
     * où il n'y a pas de requête HTTP utilisateur dont propager le token).
     *
     * @return le token d'accès, ou null en cas d'échec.
     */
    public String getServiceAccountToken() {
        try {
            return getAdminToken();
        } catch (Exception e) {
            log.warn("Impossible de récupérer un token service account Keycloak : {}", e.getMessage());
            return null;
        }
    }

    /**
     * Crée un utilisateur Keycloak à partir d'un contact.
     * Le username utilisé est l'identifiantUnique du contact.
     */
    /**
     * Crée un utilisateur Keycloak à partir d'un contact "classique" (Client).
     * Le username utilisé est l'identifiantUnique du contact.
     */
    public String createUserFromContact(ContactDTO contact) {
        if (contact.getIdentifiantUnique() == null || contact.getIdentifiantUnique().isBlank()) {
            throw new IllegalStateException("Le contact n'a pas encore d'identifiant unique");
        }
        return createKeycloakUser(contact.getIdentifiantUnique(), contact.getNomPrenom(), contact.getEmail(), resolveClientGroup());
    }

    /**
     * Nom du groupe Keycloak auquel sont rattachés les comptes clients
     * (propriété keycloak-admin.client-group, défaut GPM_CLIENT).
     */
    private String resolveClientGroup() {
        String configured = trimToNull(env != null ? env.getProperty("keycloak-admin.client-group") : null);
        return configured != null ? configured : "GPM_CLIENT";
    }

    /**
     * Crée un utilisateur Keycloak à partir d'un ContactSociete.
     * Le username utilisé est le matricule du contact société.
     */
    public String createUserFromContactSociete(com.gpm.project.service.dto.ContactSocieteDTO contactSociete) {
        if (contactSociete.getMatricule() == null || contactSociete.getMatricule().isBlank()) {
            throw new IllegalStateException("Le contact société n'a pas encore de matricule");
        }
        return createKeycloakUser(contactSociete.getMatricule(), contactSociete.getNomPrenom(), contactSociete.getEmail(), null);
    }

    /**
     * Logique commune de création d'un utilisateur Keycloak.
     */
    private String createKeycloakUser(String username, String nomPrenom, String email, String groupToAssign) {
        String token = getAdminToken();
        String usersUri = resolveServerUrl() + "/admin/realms/" + resolveRealm() + "/users";

        String[] nameParts = nomPrenom != null ? nomPrenom.trim().split("\\s+", 2) : new String[] { "", "" };
        String firstName = nameParts.length > 0 ? nameParts[0] : "";
        String lastName = nameParts.length > 1 ? nameParts[1] : "";

        String defaultPassword = generateRandomPassword();

        Map<String, Object> credentials = new HashMap<>();
        credentials.put("type", "password");
        credentials.put("value", defaultPassword);
        credentials.put("temporary", true);

        Map<String, Object> body = new HashMap<>();
        body.put("username", username);
        body.put("firstName", firstName);
        body.put("lastName", lastName);
        body.put("email", email);
        body.put("emailVerified", true);
        body.put("enabled", true);
        body.put("credentials", List.of(credentials));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        ResponseEntity<Void> created;
        try {
            created = restTemplate.postForEntity(usersUri, request, Void.class);
            log.info("Utilisateur Keycloak créé pour {}", username);
        } catch (HttpClientErrorException.Conflict e) {
            throw new IllegalStateException("Un utilisateur Keycloak avec le username '" + username + "' existe déjà");
        }

        if (groupToAssign != null) {
            // Keycloak renvoie l'id du nouvel utilisateur dans le header Location (.../users/{id})
            String userId = extractIdFromLocation(created.getHeaders().getLocation());
            if (userId == null) {
                userId = findUserIdByUsername(username, token);
            }

            try {
                addUserToGroup(userId, groupToAssign, token);
                log.info("Utilisateur Keycloak {} ajouté au groupe {}", username, groupToAssign);
            } catch (Exception e) {
                // Compensation : on supprime le compte pour ne pas laisser un utilisateur hors groupe
                log.error("Échec de l'ajout de {} au groupe {} : {}", username, groupToAssign, e.getMessage());
                deleteUserQuietly(userId, token);
                throw new IllegalStateException(
                    "Le compte n'a pas pu être créé : impossible de l'ajouter au groupe '" + groupToAssign + "' (" + e.getMessage() + ")"
                );
            }
        }

        return defaultPassword;
    }

    /**
     * Ajoute un utilisateur Keycloak à un groupe existant (recherché par son nom).
     * Les rôles du groupe sont hérités automatiquement par l'utilisateur.
     */
    private void addUserToGroup(String userId, String groupName, String token) {
        if (userId == null) {
            throw new IllegalStateException("id de l'utilisateur Keycloak introuvable");
        }
        String realmBase = resolveServerUrl() + "/admin/realms/" + resolveRealm();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);

        // 1. Retrouver l'id du groupe
        String groupId = findGroupIdByName(groupName, token);
        if (groupId == null) {
            throw new IllegalStateException("le groupe '" + groupName + "' n'existe pas dans le realm " + resolveRealm());
        }

        // 2. Ajouter l'utilisateur au groupe
        restTemplate.exchange(
            realmBase + "/users/" + userId + "/groups/" + groupId,
            HttpMethod.PUT,
            new HttpEntity<>(headers),
            Void.class
        );
    }

    /**
     * Recherche l'id d'un groupe de premier niveau par son nom exact.
     */
    @SuppressWarnings("unchecked")
    private String findGroupIdByName(String groupName, String token) {
        String searchUri = UriComponentsBuilder
            .fromUriString(resolveServerUrl() + "/admin/realms/" + resolveRealm() + "/groups")
            .queryParam("search", groupName)
            .build()
            .toUriString();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);

        ResponseEntity<List> response = restTemplate.exchange(searchUri, HttpMethod.GET, new HttpEntity<>(headers), List.class);
        List<Map<String, Object>> groups = (List<Map<String, Object>>) response.getBody();
        if (groups == null) {
            return null;
        }
        return groups
            .stream()
            .filter(g -> groupName.equals(g.get("name")))
            .map(g -> (String) g.get("id"))
            .findFirst()
            .orElse(null);
    }

    private String extractIdFromLocation(URI location) {
        if (location == null) {
            return null;
        }
        String path = location.getPath();
        int idx = path.lastIndexOf('/');
        return idx >= 0 && idx < path.length() - 1 ? path.substring(idx + 1) : null;
    }

    private void deleteUserQuietly(String userId, String token) {
        if (userId == null) {
            return;
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(token);
            restTemplate.exchange(
                resolveServerUrl() + "/admin/realms/" + resolveRealm() + "/users/" + userId,
                HttpMethod.DELETE,
                new HttpEntity<>(headers),
                Void.class
            );
            log.info("Utilisateur Keycloak {} supprimé (rollback)", userId);
        } catch (Exception ex) {
            log.warn("Rollback impossible pour l'utilisateur Keycloak {} : {}", userId, ex.getMessage());
        }
    }

    /**
     * Génère un mot de passe aléatoire sécurisé (au moins une majuscule,
     * une minuscule, un chiffre et un caractère spécial).
     */
    private String generateRandomPassword() {
        String upper = "ABCDEFGHJKLMNPQRSTUVWXYZ";
        String lower = "abcdefghijkmnopqrstuvwxyz";
        String digits = "23456789";
        String special = "!@#$%&*";
        String allChars = upper + lower + digits + special;

        SecureRandom random = new SecureRandom();
        StringBuilder password = new StringBuilder();

        password.append(upper.charAt(random.nextInt(upper.length())));
        password.append(lower.charAt(random.nextInt(lower.length())));
        password.append(digits.charAt(random.nextInt(digits.length())));
        password.append(special.charAt(random.nextInt(special.length())));

        int length = 10;
        for (int i = password.length(); i < length; i++) {
            password.append(allChars.charAt(random.nextInt(allChars.length())));
        }

        List<Character> chars = new java.util.ArrayList<>();
        for (char c : password.toString().toCharArray()) {
            chars.add(c);
        }
        java.util.Collections.shuffle(chars, random);

        StringBuilder shuffled = new StringBuilder();
        chars.forEach(shuffled::append);

        return shuffled.toString();
    }

    /**
     * Réinitialise le mot de passe d'un utilisateur Keycloak existant.
     * Génère un nouveau mot de passe temporaire que l'utilisateur devra changer
     * à sa prochaine connexion.
     *
     * @param username le username Keycloak (= identifiantUnique du contact).
     * @return le nouveau mot de passe généré.
     */
    public String resetPasswordForUser(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalStateException("Le contact n'a pas d'identifiant unique");
        }

        String token = getAdminToken();
        String userId = findUserIdByUsername(username, token);

        if (userId == null) {
            throw new IllegalStateException("Aucun utilisateur Keycloak trouvé pour le username '" + username + "'");
        }

        String resetPasswordUri =
            resolveServerUrl() + "/admin/realms/" + resolveRealm() + "/users/" + userId + "/reset-password";

        String newPassword = generateRandomPassword();

        Map<String, Object> credential = new HashMap<>();
        credential.put("type", "password");
        credential.put("value", newPassword);
        credential.put("temporary", true); // forcé de changer au prochain login

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(token);

        HttpEntity<Map<String, Object>> request = new HttpEntity<>(credential, headers);

        restTemplate.put(resetPasswordUri, request);
        log.info("Mot de passe réinitialisé pour l'utilisateur Keycloak {}", username);

        return newPassword;
    }

    /**
     * Récupère l'état réel de tous les comptes du realm, indexé par username (en minuscules).
     * Valeurs : "ACTIF", "EN_COURS" (mot de passe temporaire non changé), "DESACTIVE".
     * Un username absent de la map = aucun compte Keycloak.
     */
    @SuppressWarnings("unchecked")
    public Map<String, String> fetchAccountStatusByUsername() {
        String token = getAdminToken();
        String usersUri = resolveServerUrl() + "/admin/realms/" + resolveRealm() + "/users";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        HttpEntity<Void> request = new HttpEntity<>(headers);

        Map<String, String> result = new HashMap<>();
        final int pageSize = 500;
        int first = 0;

        while (true) {
            String pageUri = usersUri + "?first=" + first + "&max=" + pageSize + "&briefRepresentation=false";
            ResponseEntity<List> response = restTemplate.exchange(pageUri, HttpMethod.GET, request, List.class);
            List<Map<String, Object>> page = (List<Map<String, Object>>) response.getBody();

            if (page == null || page.isEmpty()) {
                break;
            }

            for (Map<String, Object> user : page) {
                String username = (String) user.get("username");
                if (username == null) {
                    continue;
                }
                boolean enabled = Boolean.TRUE.equals(user.get("enabled"));
                List<String> requiredActions = (List<String>) user.get("requiredActions");

                String status;
                if (!enabled) {
                    status = "DESACTIVE";
                } else if (requiredActions != null && requiredActions.contains("UPDATE_PASSWORD")) {
                    status = "EN_COURS";
                } else {
                    status = "ACTIF";
                }
                result.put(username.trim().toLowerCase(Locale.ROOT), status);
            }

            if (page.size() < pageSize) {
                break;
            }
            first += pageSize;
        }

        log.debug("{} comptes Keycloak récupérés", result.size());
        return result;
    }

    /**
     * Recherche l'id interne Keycloak (UUID) d'un utilisateur à partir de son username.
     *
     * @param username le username à rechercher.
     * @param token le token admin déjà obtenu.
     * @return l'id Keycloak, ou null si non trouvé.
     */
    private String findUserIdByUsername(String username, String token) {
        String searchUri =
            resolveServerUrl() + "/admin/realms/" + resolveRealm() + "/users?username=" + username + "&exact=true";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        HttpEntity<Void> request = new HttpEntity<>(headers);

        ResponseEntity<List> response = restTemplate.exchange(searchUri, org.springframework.http.HttpMethod.GET, request, List.class);

        List body = response.getBody();
        if (body == null || body.isEmpty()) {
            return null;
        }

        Map<String, Object> user = (Map<String, Object>) body.get(0);
        return (String) user.get("id");
    }
}
