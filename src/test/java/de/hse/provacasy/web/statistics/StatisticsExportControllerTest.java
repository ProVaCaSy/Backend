package de.hse.provacasy.web.statistics;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import static org.mockito.Mockito.*;
import static org.springframework.http.HttpHeaders.CONTENT_DISPOSITION;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import de.hse.provacasy.exception.InvalidRequestException;
import de.hse.provacasy.security.KeycloakJwtAuthenticationConverter;
import de.hse.provacasy.security.SecurityConfig;
import de.hse.provacasy.statistics.StatisticsExport;
import de.hse.provacasy.statistics.StatisticsExportController;
import de.hse.provacasy.statistics.StatisticsExportService;

@WebMvcTest(StatisticsExportController.class)
@Import({SecurityConfig.class, KeycloakJwtAuthenticationConverter.class})
class StatisticsExportControllerTest {
    private static final String URL = "/api/statistics/export";

    @Autowired MockMvc mvc;
    @MockitoBean StatisticsExportService service;
    @MockitoBean JwtDecoder decoder;

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static StatisticsExport file(byte[] content, String filename, MediaType contentType) {
        return new StatisticsExport(new ByteArrayResource(content), filename, contentType);
    }

    @Test
    void secretariatGetsCsv() throws Exception {
        when(service.export(eq(2026), eq("csv"), any()))
                .thenReturn(file("a;b".getBytes(), "statistics-2026.csv", MediaType.parseMediaType("text/csv")));
        mvc.perform(get(URL).param("year", "2026").param("type", "csv").with(role("SECRETARIAT")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/csv"))
                .andExpect(header().string(CONTENT_DISPOSITION, "attachment; filename=\"statistics-2026.csv\""))
                .andExpect(content().string("a;b"));
    }

    @Test
    void deanGetsPdf() throws Exception {
        when(service.export(eq(2026), eq("pdf"), any()))
                .thenReturn(file(new byte[] {1}, "statistics-2026.pdf", MediaType.APPLICATION_PDF));
        mvc.perform(get(URL).param("year", "2026").param("type", "pdf").with(role("DEAN")))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(new byte[] {1}));
    }

    @Test
    void professorGets403() throws Exception {
        mvc.perform(get(URL).param("type", "csv").with(role("PROFESSOR"))).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void withoutTokenGets401() throws Exception {
        mvc.perform(get(URL).param("type", "csv")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void missingTypeGets400() throws Exception {
        mvc.perform(get(URL).with(role("DEAN"))).andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void invalidTypeGets400() throws Exception {
        when(service.export(any(), eq("xlsx"), any())).thenThrow(new InvalidRequestException("Unknown type"));
        mvc.perform(get(URL).param("type", "xlsx").with(role("DEAN"))).andExpect(status().isBadRequest());
    }

    @Test
    void invalidYearGets400() throws Exception {
        mvc.perform(get(URL).param("type", "csv").param("year", "1999").with(role("DEAN")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
