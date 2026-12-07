package de.hs_esslingen.provacasy_backend.entitlement;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.hs_esslingen.provacasy_backend.api.VacationEntitlementsApi;
import de.hs_esslingen.provacasy_backend.dto.VacationEntitlementRequest;

@RestController
@RequestMapping("/api")
public class VacationEntitlementController implements VacationEntitlementsApi {

    private final VacationEntitlementService service;

    public VacationEntitlementController(VacationEntitlementService service) {
        this.service = service;
    }

    @Override
    @PreAuthorize("hasRole('SECRETARIAT')")
    public ResponseEntity<de.hs_esslingen.provacasy_backend.dto.VacationEntitlement>
            setVacationEntitlement(UUID userId, Integer year, VacationEntitlementRequest request) {
        return ResponseEntity.ok(service.setEntitlement(userId, year, request));
    }
}
