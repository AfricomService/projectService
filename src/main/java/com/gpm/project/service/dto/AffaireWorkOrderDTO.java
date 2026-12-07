package com.gpm.project.service.dto;

import com.gpm.project.domain.enumeration.StatutAffaire;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Minimalist Affaire DTO tailored for WorkOrder selection, pre-filling and list display.
 */
public class AffaireWorkOrderDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Integer numAffaire;

    private String identifiantUnique;

    private String designationAffaire;

    private StatutAffaire statut;

    private Long societeId;

    private String societeCode;

    private String societeRaisonSociale;

    private List<SocieteRefDTO> societesIntermediaires = new ArrayList<>();

    private Long clientId;

    private String clientRaisonSociale;

    private Long clientCommande;

    private String responsableProjetId;

    private boolean canRead;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getNumAffaire() {
        return numAffaire;
    }

    public void setNumAffaire(Integer numAffaire) {
        this.numAffaire = numAffaire;
    }

    public String getIdentifiantUnique() {
        return identifiantUnique;
    }

    public void setIdentifiantUnique(String identifiantUnique) {
        this.identifiantUnique = identifiantUnique;
    }

    public String getDesignationAffaire() {
        return designationAffaire;
    }

    public void setDesignationAffaire(String designationAffaire) {
        this.designationAffaire = designationAffaire;
    }

    public StatutAffaire getStatut() {
        return statut;
    }

    public void setStatut(StatutAffaire statut) {
        this.statut = statut;
    }

    public Long getSocieteId() {
        return societeId;
    }

    public void setSocieteId(Long societeId) {
        this.societeId = societeId;
    }

    public String getSocieteCode() {
        return societeCode;
    }

    public void setSocieteCode(String societeCode) {
        this.societeCode = societeCode;
    }

    public String getSocieteRaisonSociale() {
        return societeRaisonSociale;
    }

    public void setSocieteRaisonSociale(String societeRaisonSociale) {
        this.societeRaisonSociale = societeRaisonSociale;
    }

    public List<SocieteRefDTO> getSocietesIntermediaires() {
        return societesIntermediaires;
    }

    public void setSocietesIntermediaires(List<SocieteRefDTO> societesIntermediaires) {
        this.societesIntermediaires = societesIntermediaires != null ? societesIntermediaires : new ArrayList<>();
    }

    public Long getClientId() {
        return clientId;
    }

    public void setClientId(Long clientId) {
        this.clientId = clientId;
    }

    public String getClientRaisonSociale() {
        return clientRaisonSociale;
    }

    public void setClientRaisonSociale(String clientRaisonSociale) {
        this.clientRaisonSociale = clientRaisonSociale;
    }

    public Long getClientCommande() {
        return clientCommande;
    }

    public void setClientCommande(Long clientCommande) {
        this.clientCommande = clientCommande;
    }

    public String getResponsableProjetId() {
        return responsableProjetId;
    }

    public void setResponsableProjetId(String responsableProjetId) {
        this.responsableProjetId = responsableProjetId;
    }

    public boolean isCanRead() {
        return canRead;
    }

    public void setCanRead(boolean canRead) {
        this.canRead = canRead;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof AffaireWorkOrderDTO)) {
            return false;
        }
        AffaireWorkOrderDTO that = (AffaireWorkOrderDTO) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
