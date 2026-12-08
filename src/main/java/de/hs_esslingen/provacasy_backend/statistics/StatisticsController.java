package de.hs_esslingen.provacasy_backend.statistics;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.hs_esslingen.provacasy_backend.api.StatisticsApi;
import de.hs_esslingen.provacasy_backend.dto.StatisticsResponse;

@RestController
@RequestMapping("/api")
public class StatisticsController implements StatisticsApi {

    private final StatisticsService service;

    public StatisticsController(StatisticsService service) {
        this.service = service;
    }

    @Override
    @PreAuthorize("hasAnyRole('PROFESSOR', 'SECRETARIAT', 'DEAN')")
    public ResponseEntity<StatisticsResponse> getStatistics(Integer year) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No authenticated user");
        }
        return ResponseEntity.ok(service.getStatistics(year, jwt));
    }
}
