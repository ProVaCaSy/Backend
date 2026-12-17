package de.hse.provacasy.entitlement;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.hse.provacasy.api.VacationEntitlementsApi;
import de.hse.provacasy.dto.VacationEntitlementDTO;
import de.hse.provacasy.dto.VacationEntitlementRequestDTO;

@RestController
@RequestMapping("/api")
public class VacationEntitlementController implements VacationEntitlementsApi {

    private final VacationEntitlementService service;

    public VacationEntitlementController(VacationEntitlementService service) {
        this.service = service;
    }

    @Override
    @PreAuthorize("hasRole('SECRETARIAT')")
    public ResponseEntity<VacationEntitlementDTO>
            setVacationEntitlement(UUID userId, Integer year, VacationEntitlementRequestDTO request) {
        return ResponseEntity.ok(service.setEntitlement(userId, year, request));
    }
}
