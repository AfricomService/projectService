package com.gpm.project.service;

import com.gpm.project.client.UserRestClient;
import com.gpm.project.domain.Vehicule;
import com.gpm.project.repository.VehiculeRepository;
import com.gpm.project.security.SecurityUtils;
import com.gpm.project.service.dto.VehiculeDTO;
import com.gpm.project.service.mapper.VehiculeMapper;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


/**
 * Service Implementation for managing {@link Vehicule}.
 */
@Service
@Transactional
public class VehiculeService {

    private final Logger log = LoggerFactory.getLogger(VehiculeService.class);

    private final VehiculeRepository vehiculeRepository;

    private final VehiculeMapper vehiculeMapper;

    private final UserRestClient userRestClient;   // ← ce champ doit exister

    public VehiculeService(
        VehiculeRepository vehiculeRepository,
        VehiculeMapper vehiculeMapper,
        UserRestClient userRestClient               // ← et ce paramètre dans le constructeur
    ) {
        this.vehiculeRepository = vehiculeRepository;
        this.vehiculeMapper = vehiculeMapper;
        this.userRestClient = userRestClient;        // ← et cette affectation
    }

    /**
     * Save a vehicule.
     *
     * @param vehiculeDTO the entity to save.
     * @return the persisted entity.
     */
    public VehiculeDTO save(VehiculeDTO vehiculeDTO) {
        log.debug("Request to save Vehicule : {}", vehiculeDTO);

        vehiculeDTO.setCreatedAt(ZonedDateTime.now());
        vehiculeDTO.setUpdatedAt(ZonedDateTime.now());
        vehiculeDTO.setCreatedBy(SecurityUtils.getCurrentUserLogin().get());
        vehiculeDTO.setUpdatedBy(SecurityUtils.getCurrentUserLogin().get());
        vehiculeDTO.setCreatedByUserLogin(userRestClient.getCurrentUserId());
        vehiculeDTO.setUpdatedByUserLogin(userRestClient.getCurrentUserId());

        Vehicule vehicule = vehiculeMapper.toEntity(vehiculeDTO);
        vehicule = vehiculeRepository.save(vehicule);
        return vehiculeMapper.toDto(vehicule);
    }

    /**
     * Update a vehicule.
     *
     * @param vehiculeDTO the entity to save.
     * @return the persisted entity.
     */
    public VehiculeDTO update(VehiculeDTO vehiculeDTO) {
        log.debug("Request to update Vehicule : {}", vehiculeDTO);

        vehiculeDTO.setUpdatedAt(ZonedDateTime.now());
        vehiculeDTO.setUpdatedBy(SecurityUtils.getCurrentUserLogin().get());
        vehiculeDTO.setUpdatedByUserLogin(userRestClient.getCurrentUserId());

        Vehicule vehicule = vehiculeMapper.toEntity(vehiculeDTO);
        vehicule = vehiculeRepository.save(vehicule);
        return vehiculeMapper.toDto(vehicule);
    }

    /**
     * Partially update a vehicule.
     *
     * @param vehiculeDTO the entity to update partially.
     * @return the persisted entity.
     */
    public Optional<VehiculeDTO> partialUpdate(VehiculeDTO vehiculeDTO) {
        log.debug("Request to partially update Vehicule : {}", vehiculeDTO);

        return vehiculeRepository
            .findById(vehiculeDTO.getId())
            .map(existingVehicule -> {
                vehiculeMapper.partialUpdate(existingVehicule, vehiculeDTO);

                return existingVehicule;
            })
            .map(vehiculeRepository::save)
            .map(vehiculeMapper::toDto);
    }

    /**
     * Get all the vehicules.
     *
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Page<VehiculeDTO> findAll(Pageable pageable) {
        log.debug("Request to get all Vehicules");
        return vehiculeRepository.findAll(pageable).map(vehiculeMapper::toDto);
    }

    /**
     * Get all the vehicules with eager load of many-to-many relationships.
     *
     * @return the list of entities.
     */
    public Page<VehiculeDTO> findAllWithEagerRelationships(Pageable pageable) {
        return vehiculeRepository.findAllWithEagerRelationships(pageable).map(vehiculeMapper::toDto);
    }

    /**
     * Get all the vehicules belonging to the agences of a given societe.
     *
     * @param societeId the id of the societe.
     * @param pageable the pagination information.
     * @return the list of entities.
     */
    @Transactional(readOnly = true)
    public Page<VehiculeDTO> findAllBySocieteId(Long societeId, Pageable pageable) {
        log.debug("Request to get all Vehicules for Societe : {}", societeId);
        return vehiculeRepository.findAllBySocieteId(societeId, pageable).map(vehiculeMapper::toDto);
    }

    /**
     * Get one vehicule by id.
     *
     * @param id the id of the entity.
     * @return the entity.
     */
    @Transactional(readOnly = true)
    public Optional<VehiculeDTO> findOne(Long id) {
        log.debug("Request to get Vehicule : {}", id);
        return vehiculeRepository.findOneWithEagerRelationships(id).map(vehiculeMapper::toDto);
    }

    @Transactional(readOnly = true)
    public List<VehiculeDTO> findAllByIds(List<Long> ids) {
        log.debug("Request to get Vehicules by ids : {}", ids);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return vehiculeRepository.findAllWithToOneRelationshipsByIdIn(ids).stream().map(vehiculeMapper::toDto).collect(Collectors.toList());
    }

    /**
     * Delete the vehicule by id.
     *
     * @param id the id of the entity.
     */
    public void delete(Long id) {
        log.debug("Request to delete Vehicule : {}", id);
        vehiculeRepository.deleteById(id);
    }
}
