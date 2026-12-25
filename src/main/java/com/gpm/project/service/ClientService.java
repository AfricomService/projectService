package com.gpm.project.service;

import com.gpm.project.client.UserRestClient;
import com.gpm.project.domain.Client;
import com.gpm.project.repository.ClientRepository;
import com.gpm.project.security.SecurityUtils;
import com.gpm.project.service.dto.ClientDTO;
import com.gpm.project.service.mapper.ClientMapper;
import com.gpm.project.web.rest.errors.BadRequestAlertException;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.acls.domain.BasePermission;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service Implementation for managing {@link Client}.
 */
@Service
@Transactional
// APRÈS
public class ClientService {

    private final Logger log = LoggerFactory.getLogger(ClientService.class);

    private final ClientRepository clientRepository;

    private final ClientMapper clientMapper;

    private final UserRestClient userRestClient;

    private final AclUtilService aclUtilService;
    private final NumsequentielleService numsequentielleService;

    public ClientService(
        ClientRepository clientRepository,
        ClientMapper clientMapper,
        UserRestClient userRestClient,
        AclUtilService aclUtilService,
        NumsequentielleService numsequentielleService
    ) {
        this.clientRepository = clientRepository;
        this.clientMapper = clientMapper;
        this.userRestClient = userRestClient;
        this.aclUtilService = aclUtilService;
        this.numsequentielleService = numsequentielleService;
    }

    /**
     * Génère l'identifiant unique du client puis l'enregistre en une seule opération.
     *
     * @param clientDTO le client à créer (sans id).
     * @return le client créé, avec son identifiantUnique généré.
     */
    public ClientDTO identifierEtEnregistrer(ClientDTO clientDTO) {
        log.debug("Request to generate identifiant and save Client : {}", clientDTO);

        // 1. Génération de l'identifiant unique
        String identifiant = numsequentielleService.genererIdentifiantClient();
        clientDTO.setIdentifiantUnique(identifiant);

        // 2. Enregistrement du client (réutilise la logique existante de save())
        return save(clientDTO);
    }

    /**
     * Save a client.
     *
     * @param clientDTO the entity to save.
     * @return the persisted entity.
     */
    public ClientDTO save(ClientDTO clientDTO) {
        log.debug("Request to save Client : {}", clientDTO);

        if (clientRepository.existsByRaisonSociale(clientDTO.getRaisonSociale())) {
            throw new BadRequestAlertException(
                "Un client avec cette raison sociale existe déjà",
                "projectServiceClient",
                "raisonsocialeexists"
            );
        }

        clientDTO.setCreatedAt(ZonedDateTime.now());
        clientDTO.setUpdatedAt(ZonedDateTime.now());
        clientDTO.setCreatedBy(SecurityUtils.getCurrentUserLogin().get());
        clientDTO.setUpdatedBy(SecurityUtils.getCurrentUserLogin().get());
        clientDTO.setUpdatedByUserLogin(userRestClient.getCurrentUserId());
        clientDTO.setCreatedByUserLogin(userRestClient.getCurrentUserId());

        if (clientDTO.getStatus() == null || clientDTO.getStatus().isBlank()) {
            clientDTO.setStatus("ACTIF");
        }

        // Initialisation du compteur de contacts (premier contact du client démarrera à 001)
        clientDTO.setNextContactNumber(1);

        Client client = clientMapper.toEntity(clientDTO);
        client = clientRepository.save(client);

        //        aclUtilService.createAcl(client);
        //
        //        aclUtilService.addPermission(client, client.getIdentifiantUnique(), BasePermission.READ);
        //        aclUtilService.addPermission(client, client.getIdentifiantUnique(), BasePermission.WRITE);

        return clientMapper.toDto(client);
    }

    @Transactional(readOnly = true)
    public List<ClientDTO> findAllByIds(List<Long> ids) {
        log.debug("Request to get Clients by ids : {}", ids);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return clientRepository.findAllByIdIn(ids).stream().map(clientMapper::toDto).collect(Collectors.toList());
    }

    /**
     * Update a client.
     *
     * @param clientDTO the entity to save.
     * @return the persisted entity.
     */
    public ClientDTO update(ClientDTO clientDTO) {
        log.debug("Request to update Client : {}", clientDTO);
        Client client = clientMapper.toEntity(clientDTO);
        client = clientRepository.save(client);
        return clientMapper.toDto(client);
    }

    /**
     * Partially update a client.
     *
     * @param clientDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Optional<ClientDTO> partialUpdate(ClientDTO clientDTO) {
        log.debug("Request to partially update Client : {}", clientDTO);

        return clientRepository
            .findById(clientDTO.getId())
            .map(existingClient -> {
                clientMapper.partialUpdate(existingClient, clientDTO);

                return existingClient;
            })
            .map(clientRepository::save)
            .map(clientMapper::toDto);
    }

    /**
     * Get all the clients.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Page<ClientDTO> findAll(Pageable pageable) {
        log.debug("Request to get all Clients");
        return clientRepository.findAllByStatusNot("DELETED", pageable).map(clientMapper::toDto);
    }

    /**
     * Get one client by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Optional<ClientDTO> findOne(Long id) {
        log.debug("Request to get Client : {}", id);
        return clientRepository.findById(id).map(clientMapper::toDto);
    }

    /**
     * Delete the client by id.
     *
     * @param id the id of the entity.
     */
    public void delete(Long id) {
        log.debug("Request to delete Client : {}", id);
        clientRepository.deleteById(id);
    }

    /**
     * Marque un client comme supprimé (suppression logique) en passant son statut à "DELETED".
     *
     * @param id l'id du client à marquer comme supprimé.
     * @return l'entité mise à jour.
     */
    public Optional<ClientDTO> softDelete(Long id) {
        log.debug("Request to soft delete Client : {}", id);

        return clientRepository
            .findById(id)
            .map(existingClient -> {
                existingClient.setStatus("DELETED");
                existingClient.setUpdatedAt(ZonedDateTime.now());
                existingClient.setUpdatedBy(SecurityUtils.getCurrentUserLogin().get());
                existingClient.setUpdatedByUserLogin(userRestClient.getCurrentUserId());
                return existingClient;
            })
            .map(clientRepository::save)
            .map(clientMapper::toDto);
    }

    /**
     * Active un client en passant son statut à "ACTIF".
     *
     * @param id l'id du client à activer.
     * @return l'entité mise à jour.
     */
    public Optional<ClientDTO> activer(Long id) {
        log.debug("Request to activate Client : {}", id);

        return clientRepository
            .findById(id)
            .map(existingClient -> {
                existingClient.setStatus("ACTIF");
                existingClient.setUpdatedAt(ZonedDateTime.now());
                existingClient.setUpdatedBy(SecurityUtils.getCurrentUserLogin().get());
                existingClient.setUpdatedByUserLogin(userRestClient.getCurrentUserId());
                return existingClient;
            })
            .map(clientRepository::save)
            .map(clientMapper::toDto);
    }

    /**
     * Désactive un client en passant son statut à "DEACTIVATED".
     *
     * @param id l'id du client à désactiver.
     * @return l'entité mise à jour.
     */
    public Optional<ClientDTO> desactiver(Long id) {
        log.debug("Request to deactivate Client : {}", id);

        return clientRepository
            .findById(id)
            .map(existingClient -> {
                existingClient.setStatus("DEACTIVATED");
                existingClient.setUpdatedAt(ZonedDateTime.now());
                existingClient.setUpdatedBy(SecurityUtils.getCurrentUserLogin().get());
                existingClient.setUpdatedByUserLogin(userRestClient.getCurrentUserId());
                return existingClient;
            })
            .map(clientRepository::save)
            .map(clientMapper::toDto);
    }
}
