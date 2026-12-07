package com.gpm.project.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gpm.project.client.UserRestClient;
import com.gpm.project.domain.*;
import com.gpm.project.domain.enumeration.AclPermission;
import com.gpm.project.domain.enumeration.StatutAffaire;
import com.gpm.project.repository.*;
import com.gpm.project.security.AuthoritiesConstants;
import com.gpm.project.service.dto.AclDiagnosticSidsDTO;
import com.gpm.project.service.dto.AffaireDTO;
import com.gpm.project.service.dto.AffaireWorkOrderDTO;
import com.gpm.project.service.mapper.AffaireMapper;
import java.util.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class AffaireSocieteAclTest {

    @Mock
    private AclEntryRepository aclEntryRepository;

    @Mock
    private AclSidRepository aclSidRepository;

    @Mock
    private ContactSocieteRepository contactSocieteRepository;

    @Mock
    private SocieteRepository societeRepository;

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
    private RoleContactSocieteRepository roleContactSocieteRepository;

    @Mock
    private UserAuthSocieteRepository userAuthSocieteRepository;

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private ContactRepository contactRepository;

    private AclUtilService aclUtilService;
    private AffaireService affaireService;

    @BeforeEach
    void setUp() {
        aclUtilService = new AclUtilService(aclEntryRepository, aclSidRepository, contactSocieteRepository, societeRepository);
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

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(String login, String... authorities) {
        List<SimpleGrantedAuthority> auths = Arrays.stream(authorities).map(SimpleGrantedAuthority::new).collect(java.util.stream.Collectors.toList());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(login, "token", auths));
    }

    @Test
    void currentUserShouldInheritReadFromPrincipalAndIntermediateSocietySidsDynamically() {
        authenticateAs("030111", AuthoritiesConstants.USER);

        ContactSociete cs = new ContactSociete();
        cs.setMatricule("030111");
        cs.setSocieteId(10L);

        Societe soc = new Societe();
        soc.setId(10L);
        soc.setIdentifiantUnique("SOC-001");

        AclSid socSid = new AclSid();
        socSid.setId(500L);
        socSid.setSidType("SOCIETE");
        socSid.setSidValue("soc-001");
        socSid.setSidKey("SOCIETE:soc-001");

        AclEntry entry = new AclEntry();
        entry.setObjectType("AFFAIRE");
        entry.setObjectId(77L);
        entry.setSidId(500L);
        entry.setCanRead(true);
        entry.setCanWrite(false);

        when(aclSidRepository.findBySidTypeAndSidValueIn("USER", Set.of("030111"))).thenReturn(Collections.emptyList());
        when(contactSocieteRepository.findByMatriculeNormalized("030111")).thenReturn(List.of(cs));
        when(societeRepository.findAllByIdIn(Set.of(10L))).thenReturn(List.of(soc));
        when(aclSidRepository.findBySidTypeAndSidValueIn("SOCIETE", Set.of("soc-001"))).thenReturn(List.of(socSid));
        when(aclEntryRepository.findByObjectTypeAndObjectId("AFFAIRE", 77L)).thenReturn(List.of(entry));

        assertThat(aclUtilService.canRead("AFFAIRE", 77L)).isTrue();
        assertThat(aclUtilService.canWrite("AFFAIRE", 77L)).isFalse();

        // Removing the contact from SOC-001 immediately revokes dynamic READ
        when(contactSocieteRepository.findByMatriculeNormalized("030111")).thenReturn(Collections.emptyList());
        assertThat(aclUtilService.canRead("AFFAIRE", 77L)).isFalse();
    }

    @Test
    void saveAndUpdateSocietesShouldSyncSocieteReadAclsWithoutPerManagerUserEntries() {
        authenticateAs("creator", AuthoritiesConstants.USER);

        AffaireDTO input = new AffaireDTO();
        input.setDesignationAffaire("Projet Fibre");
        input.setIdentifiantUnique("AFF-01");
        input.setSocieteId(10L);
        input.setResponsableProjetUserLogin("chef.proj");

        Affaire entity = new Affaire();
        entity.setId(100L);
        entity.setSocieteId(10L);
        entity.setIdentifiantUnique("AFF-01");
        entity.setDesignationAffaire("Projet Fibre");

        AffaireDTO savedDto = new AffaireDTO();
        savedDto.setId(100L);
        savedDto.setSocieteId(10L);

        RoleContactSociete logRole = new RoleContactSociete();
        logRole.setId(1L);
        logRole.setCode("LOGISTIQUE");

        Societe socPrincipal = new Societe();
        socPrincipal.setId(10L);
        socPrincipal.setIdentifiantUnique("SOC-001");

        Societe socInter = new Societe();
        socInter.setId(20L);
        socInter.setIdentifiantUnique("SOC-002");

        when(affaireMapper.toEntity(any(AffaireDTO.class))).thenReturn(entity);
        when(affaireRepository.saveAndFlush(entity)).thenReturn(entity);
        when(affaireMapper.toDto(entity)).thenReturn(savedDto);
        when(roleContactSocieteRepository.findByCode("LOGISTIQUE")).thenReturn(Optional.of(logRole));
        when(userAuthSocieteRepository.findAllByRoleContactSocieteIdAndSocieteId(1L, 10L)).thenReturn(Collections.emptyList());
        when(affaireSocieteAdjRepository.findByAffaireId(100L)).thenReturn(Collections.emptyList());
        when(societeRepository.findAllByIdIn(Set.of(10L))).thenReturn(List.of(socPrincipal));

        when(aclSidRepository.findBySidTypeAndSidValue(anyString(), anyString())).thenAnswer(inv -> {
            String type = inv.getArgument(0);
            String val = inv.getArgument(1);
            AclSid s = new AclSid();
            s.setId((long) (type + ":" + val).hashCode());
            s.setSidType(type);
            s.setSidValue(val);
            s.setSidKey(type + ":" + val);
            return Optional.of(s);
        });
        when(aclEntryRepository.findByObjectTypeAndObjectIdAndSidId(eq("AFFAIRE"), eq(100L), anyLong())).thenReturn(Optional.empty());
        when(aclEntryRepository.findByObjectTypeAndObjectId("AFFAIRE", 100L)).thenReturn(Collections.emptyList());
        when(aclEntryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        affaireService.save(input);

        // Role MANAGER should never be queried to create per-user READ ACLs anymore
        verify(roleContactSocieteRepository, never()).findByCode("MANAGER");
        verify(aclSidRepository).findBySidTypeAndSidValue("SOCIETE", "soc-001");

        // Now attach an intermediate society SOC-002 and verify its SOCIETE SID gets synced
        AffaireSocieteAdj adj = new AffaireSocieteAdj();
        adj.setAffaireId(100L);
        adj.setSocieteId(20L);
        when(affaireRepository.findById(100L)).thenReturn(Optional.of(entity));
        when(affaireSocieteAdjRepository.findByAffaireId(100L)).thenReturn(List.of(adj));
        when(societeRepository.findAllByIdIn(Set.of(10L, 20L))).thenReturn(List.of(socPrincipal, socInter));

        authenticateAs("admin", AuthoritiesConstants.ADMIN);
        affaireService.updateSocieteAssociees(100L, List.of(20L));

        verify(aclSidRepository).findBySidTypeAndSidValue("SOCIETE", "soc-002");
    }

    @Test
    void changeStatutEtudeShouldGrantReadToClientDemandeurAndClientFinaleContacts() {
        authenticateAs("admin", AuthoritiesConstants.ADMIN);

        Client clientDemandeur = new Client();
        clientDemandeur.setId(50L);
        clientDemandeur.setIdentifiantUnique("CLI-DEM");

        Contact contactDemandeur = new Contact();
        contactDemandeur.setIdentifiantUnique("c.dem1");

        Client clientFinale = new Client();
        clientFinale.setId(60L);
        clientFinale.setIdentifiantUnique("CLI-FIN");

        Contact contactFinale = new Contact();
        contactFinale.setIdentifiantUnique("c.fin1");

        Affaire affaire = new Affaire();
        affaire.setId(88L);
        affaire.setClient(clientDemandeur);
        affaire.setClientCommande(60L);

        when(affaireRepository.findById(88L)).thenReturn(Optional.of(affaire));
        when(clientRepository.findById(60L)).thenReturn(Optional.of(clientFinale));
        when(contactRepository.findByClientId(50L)).thenReturn(List.of(contactDemandeur));
        when(contactRepository.findByClientId(60L)).thenReturn(List.of(contactFinale));
        when(aclSidRepository.findBySidTypeAndSidValue(eq("USER"), anyString())).thenAnswer(inv -> {
            String val = inv.getArgument(1);
            AclSid s = new AclSid();
            s.setId((long) val.hashCode());
            s.setSidType("USER");
            s.setSidValue(val);
            s.setSidKey("USER:" + val);
            return Optional.of(s);
        });
        when(aclEntryRepository.findByObjectTypeAndObjectIdAndSidId(eq("AFFAIRE"), eq(88L), anyLong())).thenReturn(Optional.empty());
        when(aclEntryRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        affaireService.changeStatut("EtudeOpportunite", 88L);

        verify(aclSidRepository).findBySidTypeAndSidValue("USER", "cli-dem");
        verify(aclSidRepository).findBySidTypeAndSidValue("USER", "c.dem1");
        verify(aclSidRepository).findBySidTypeAndSidValue("USER", "cli-fin");
        verify(aclSidRepository).findBySidTypeAndSidValue("USER", "c.fin1");
    }

    @Test
    void findWorkOrderOptionsShouldFilterBySocietyAclAndMapMinimalistDtoWithSocieteCodes() {
        authenticateAs("030111", AuthoritiesConstants.USER);

        ContactSociete cs = new ContactSociete();
        cs.setMatricule("030111");
        cs.setSocieteId(10L);

        Societe principal = new Societe();
        principal.setId(10L);
        principal.setIdentifiantUnique("SOC-001");
        principal.setRaisonSociale("Africom Services");

        Societe inter = new Societe();
        inter.setId(20L);
        inter.setIdentifiantUnique("SOC-002");
        inter.setRaisonSociale("Partenaire Inter");

        AclSid socSid = new AclSid();
        socSid.setId(500L);
        socSid.setSidType("SOCIETE");
        socSid.setSidValue("soc-001");

        Client client = new Client();
        client.setId(9L);
        client.setRaisonSociale("Ooredoo");

        Affaire affaire = new Affaire();
        affaire.setId(300L);
        affaire.setNumAffaire(42);
        affaire.setIdentifiantUnique("AFF-2026-042");
        affaire.setDesignationAffaire("Déploiement FTTH");
        affaire.setStatut(StatutAffaire.ExecutionDesTravaux);
        affaire.setSocieteId(10L);
        affaire.setClient(client);
        affaire.setClientCommande(99L);
        affaire.setResponsableProjetId("701");

        AffaireSocieteAdj adj = new AffaireSocieteAdj();
        adj.setAffaireId(300L);
        adj.setSocieteId(20L);

        when(aclSidRepository.findBySidTypeAndSidValueIn("USER", Set.of("030111"))).thenReturn(Collections.emptyList());
        when(contactSocieteRepository.findByMatriculeNormalized("030111")).thenReturn(List.of(cs));
        when(societeRepository.findAllByIdIn(Set.of(10L))).thenReturn(List.of(principal));
        when(aclSidRepository.findBySidTypeAndSidValueIn("SOCIETE", Set.of("soc-001"))).thenReturn(List.of(socSid));
        when(
            affaireRepository.findByStatutAndSearchAccessible(
                StatutAffaire.ExecutionDesTravaux,
                "",
                List.of(500L),
                PageRequest.of(0, 20)
            )
        )
            .thenReturn(new PageImpl<>(List.of(affaire), PageRequest.of(0, 20), 1));
        when(affaireSocieteAdjRepository.findByAffaireIdIn(List.of(300L))).thenReturn(List.of(adj));
        when(societeRepository.findAllByIdIn(Set.of(10L, 20L))).thenReturn(List.of(principal, inter));

        Page<AffaireWorkOrderDTO> page = affaireService.findWorkOrderOptions(StatutAffaire.ExecutionDesTravaux, "", PageRequest.of(0, 20));

        assertThat(page.getTotalElements()).isEqualTo(1);
        AffaireWorkOrderDTO dto = page.getContent().get(0);
        assertThat(dto.getId()).isEqualTo(300L);
        assertThat(dto.getIdentifiantUnique()).isEqualTo("AFF-2026-042");
        assertThat(dto.getSocieteCode()).isEqualTo("SOC-001");
        assertThat(dto.getSocietesIntermediaires()).hasSize(1);
        assertThat(dto.getSocietesIntermediaires().get(0).getCode()).isEqualTo("SOC-002");
        assertThat(dto.getClientId()).isEqualTo(9L);
        assertThat(dto.getClientRaisonSociale()).isEqualTo("Ooredoo");
        assertThat(dto.getClientCommande()).isEqualTo(99L);
        assertThat(dto.getResponsableProjetId()).isEqualTo("701");
        assertThat(dto.isCanRead()).isTrue();
    }

    @Test
    void diagnoseCurrentUserSidsShouldReturnPrincipalSocieteSidsAndAuthorities() {
        authenticateAs("040002", AuthoritiesConstants.USER, "ROLE_Can_Create_WO");

        ContactSociete cs1 = new ContactSociete();
        cs1.setMatricule("040002");
        cs1.setSocieteId(10L);
        ContactSociete cs2 = new ContactSociete();
        cs2.setMatricule("040002");
        cs2.setSocieteId(20L);

        Societe soc1 = new Societe();
        soc1.setId(10L);
        soc1.setIdentifiantUnique("S-0001-26");
        Societe soc2 = new Societe();
        soc2.setId(20L);
        soc2.setIdentifiantUnique("S-0002-26");

        AclSid sid1 = new AclSid();
        sid1.setSidType("SOCIETE");
        sid1.setSidValue("s-0001-26");
        AclSid sid2 = new AclSid();
        sid2.setSidType("SOCIETE");
        sid2.setSidValue("s-0002-26");

        when(contactSocieteRepository.findByMatriculeNormalized("040002")).thenReturn(List.of(cs1, cs2));
        when(societeRepository.findAllByIdIn(Set.of(10L, 20L))).thenReturn(List.of(soc1, soc2));
        when(aclSidRepository.findBySidTypeAndSidValueIn("SOCIETE", List.of("s-0001-26", "s-0002-26")))
            .thenReturn(List.of(sid1, sid2));

        AclDiagnosticSidsDTO result = aclUtilService.diagnoseCurrentUserSids();

        assertThat(result.getLogin()).isEqualTo("040002");
        assertThat(result.getPrincipalSid()).isEqualTo("040002");
        assertThat(result.getSocieteSids()).containsExactly("s-0001-26", "s-0002-26");
        assertThat(result.getEffectiveSids()).containsExactly("USER:040002", "SOCIETE:s-0001-26", "SOCIETE:s-0002-26");
        assertThat(result.getStatus()).isEqualTo("OK");
        assertThat(result.getWarnings()).isEmpty();
        assertThat(result.getTokenAuthorities()).containsExactly("ROLE_Can_Create_WO", "ROLE_USER");
    }
}
