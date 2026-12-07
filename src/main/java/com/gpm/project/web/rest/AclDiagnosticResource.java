package com.gpm.project.web.rest;

import com.gpm.project.service.AclUtilService;
import com.gpm.project.service.dto.AclDiagnosticSidsDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST diagnostic endpoint exposing the authenticated user's resolved ACL SIDs.
 */
@RestController
@RequestMapping("/api/acl-diagnostic")
public class AclDiagnosticResource {

    private final Logger log = LoggerFactory.getLogger(AclDiagnosticResource.class);

    private final AclUtilService aclUtilService;

    public AclDiagnosticResource(AclUtilService aclUtilService) {
        this.aclUtilService = aclUtilService;
    }

    /**
     * {@code GET /api/acl-diagnostic/me/sids} : returns the current user's personal and company ACL SIDs.
     */
    @GetMapping("/me/sids")
    public ResponseEntity<AclDiagnosticSidsDTO> getCurrentUserSidsDiagnostic() {
        log.debug("REST request to get ACL SIDs diagnostic for current user");
        return ResponseEntity.ok(aclUtilService.diagnoseCurrentUserSids());
    }
}
