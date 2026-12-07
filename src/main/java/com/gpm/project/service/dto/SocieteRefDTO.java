package com.gpm.project.service.dto;

import java.io.Serializable;
import java.util.Objects;

/**
 * Lightweight company reference (id, code, raisonSociale) embedded in WorkOrder views.
 */
public class SocieteRefDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String code;

    private String raisonSociale;

    public SocieteRefDTO() {}

    public SocieteRefDTO(Long id, String code, String raisonSociale) {
        this.id = id;
        this.code = code;
        this.raisonSociale = raisonSociale;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getRaisonSociale() {
        return raisonSociale;
    }

    public void setRaisonSociale(String raisonSociale) {
        this.raisonSociale = raisonSociale;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof SocieteRefDTO)) {
            return false;
        }
        SocieteRefDTO that = (SocieteRefDTO) o;
        return Objects.equals(id, that.id) && Objects.equals(code, that.code);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, code);
    }
}
