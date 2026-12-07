package com.gpm.project.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gpm.project.config.KeycloakAdminProperties;
import com.gpm.project.service.dto.ContactDTO;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.client.RestTemplate;

class KeycloakAdminServiceTest {

    @Test
    void shouldFallbackToOidcIssuerUriAndClientCredentialsWhenKeycloakAdminPropertiesMissing() {
        KeycloakAdminProperties props = new KeycloakAdminProperties();
        MockEnvironment env = new MockEnvironment()
            .withProperty("spring.security.oauth2.client.provider.oidc.issuer-uri", "http://testafricom/auth/realms/AfricomProd")
            .withProperty("spring.security.oauth2.client.registration.oidc.client-id", "gpm")
            .withProperty("spring.security.oauth2.client.registration.oidc.client-secret", "secret-val");

        RestTemplate restTemplate = mock(RestTemplate.class);
        when(
            restTemplate.postForEntity(
                eq("http://testafricom/auth/realms/AfricomProd/protocol/openid-connect/token"),
                any(HttpEntity.class),
                eq(Map.class)
            )
        )
            .thenReturn(ResponseEntity.ok(Map.of("access_token", "tok-123")));
        when(
            restTemplate.postForEntity(
                eq("http://testafricom/auth/admin/realms/AfricomProd/users"),
                any(HttpEntity.class),
                eq(Void.class)
            )
        )
            .thenReturn(ResponseEntity.ok().build());

        KeycloakAdminService service = new KeycloakAdminService(props, env);
        service.setRestTemplate(restTemplate);

        ContactDTO contact = new ContactDTO();
        contact.setIdentifiantUnique("C-0004-26-001");
        contact.setNomPrenom("Ahmed Test");
        contact.setEmail("ahmed@example.com");

        String password = service.createUserFromContact(contact);

        assertThat(password).isNotBlank();
        verify(restTemplate)
            .postForEntity(
                eq("http://testafricom/auth/realms/AfricomProd/protocol/openid-connect/token"),
                any(HttpEntity.class),
                eq(Map.class)
            );
        verify(restTemplate)
            .postForEntity(
                eq("http://testafricom/auth/admin/realms/AfricomProd/users"),
                any(HttpEntity.class),
                eq(Void.class)
            );
    }

    @Test
    void shouldThrowExplicitMessageWhenNoKeycloakConfigExists() {
        KeycloakAdminService service = new KeycloakAdminService(new KeycloakAdminProperties(), new MockEnvironment());

        ContactDTO contact = new ContactDTO();
        contact.setIdentifiantUnique("C-0004-26-001");

        assertThatThrownBy(() -> service.createUserFromContact(contact))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("keycloak-admin.server-url");
    }
}
