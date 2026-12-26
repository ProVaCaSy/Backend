package de.hse.provacasy.statistics;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.hse.provacasy.api.StatisticsExportApi;
import de.hse.provacasy.dto.ExportTypeDTO;

@RestController
@RequestMapping("/api")
public class StatisticsExportController implements StatisticsExportApi {

    private final StatisticsExportService service;

    public StatisticsExportController(StatisticsExportService service) {
        this.service = service;
    }

    @Override
    @PreAuthorize("hasAnyRole('SECRETARIAT', 'DEAN')")
    public ResponseEntity<Resource> exportStatistics(ExportTypeDTO type, Integer year) {
        if (!(SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "No authenticated user");
        }
        StatisticsExport export = service.export(year, type, jwt);
        String disposition = ContentDisposition.attachment().filename(export.filename()).build().toString();
        return ResponseEntity.ok().contentType(export.contentType())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition).body(export.content());
    }
}
