package com.gpm.project.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.gpm.project.client.UserRestClient;
import com.gpm.project.domain.Affaire;
import com.gpm.project.domain.Client;
import com.gpm.project.domain.ContactSociete;
import com.gpm.project.repository.*;
import com.gpm.project.service.dto.AffaireAclInfoDTO;
import com.gpm.project.service.mapper.AffaireMapper;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AffaireServiceAclInfoTest {

    @Mock
    private AffaireRepository affaireRepository;

    @Mock
    private AffaireMapper affaireMapper;

    @Mock
    private UserRestClient userRestClient;

    @Mock
    private AffaireSocieteAdjRepository affaireSocieteAdjRepository;

    @Mock
    private NumsequentielleService numsequentielleService;

    @Mock
    private AclUtilService aclUtilService;

    @Mock
    private RoleContactSocieteRepository roleContactSocieteRepository;

    @Mock
    private UserAuthSocieteRepository userAuthSocieteRepository;

    @Mock
    private ContactSocieteRepository contactSocieteRepository;

    @Mock
    private SocieteRepository societeRepository;

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private ContactRepository contactRepository;

    private AffaireService affaireService;

    @BeforeEach
    void setUp() {
        affaireService = new AffaireService(
            affaireRepository,
            affaireMapper,
            userRestClient,
            affaireSocieteAdjRepository,
            numsequentielleService,
            aclUtilService,
            roleContactSocieteRepository,
            userAuthSocieteRepository,
            contactSocieteRepository,
            societeRepository,
            clientRepository,
            contactRepository
        );
    }

    @Test
    void getMatriculesToGrantPermissionShouldReturnEmptyWhenRoleMissing() {
        when(roleContactSocieteRepository.findByCode("ACHAT")).thenReturn(Optional.empty());

        assertThat(affaireService.getMatriculesToGrantPermission("ACHAT", 5L)).isEmpty();
        verifyNoInteractions(userAuthSocieteRepository);
    }

    @Test
    void getAffaireAclInfoShouldResolveSocieteClientAndResponsableMatricule() {
        Client client = new Client();
        client.setId(99L);

        Affaire affaire = new Affaire();
        affaire.setId(7L);
        affaire.setSocieteId(12L);
        affaire.setClient(client);
        affaire.setResponsableProjetId("44");
        affaire.setResponsableProjetUserLogin("chef.projet");

        ContactSociete contact = new ContactSociete();
        contact.setId(44L);
        contact.setMatricule("ChefMatricule");

        when(affaireRepository.findById(7L)).thenReturn(Optional.of(affaire));
        when(contactSocieteRepository.findById(44L)).thenReturn(Optional.of(contact));

        Optional<AffaireAclInfoDTO> info = affaireService.getAffaireAclInfo(7L);

        assertThat(info).isPresent();
        assertThat(info.get().getSocieteId()).isEqualTo(12L);
        assertThat(info.get().getClientId()).isEqualTo(99L);
        assertThat(info.get().getResponsableProjetUserLogin()).isEqualTo("chef.projet");
        assertThat(info.get().getResponsableProjetMatricule()).isEqualTo("ChefMatricule");
    }
}
