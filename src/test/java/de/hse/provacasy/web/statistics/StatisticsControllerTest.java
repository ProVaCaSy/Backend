package de.hse.provacasy.web.statistics;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import de.hse.provacasy.dto.StatisticsResponseDTO;
import de.hse.provacasy.security.KeycloakJwtAuthenticationConverter;
import de.hse.provacasy.security.SecurityConfig;
import de.hse.provacasy.statistics.StatisticsController;
import de.hse.provacasy.statistics.StatisticsService;

@WebMvcTest(StatisticsController.class)
@Import({SecurityConfig.class, KeycloakJwtAuthenticationConverter.class})
class StatisticsControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean StatisticsService service;
    @MockitoBean JwtDecoder decoder;

    @ParameterizedTest
    @ValueSource(strings = {"PROFESSOR", "SECRETARIAT", "DEAN"})
    void allowsStatisticsForApplicationRoles(String role) throws Exception {
        var response = new StatisticsResponseDTO();
        response.setYear(2026);
        response.setUsers(List.of());
        when(service.getStatistics(eq(2026), any())).thenReturn(response);
        mvc.perform(get("/api/statistics").param("year", "2026")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.year").value(2026));
    }

    @Test
    void rejectsUnauthenticatedAndStudent() throws Exception {
        mvc.perform(get("/api/statistics")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/statistics").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidYear() throws Exception {
        mvc.perform(get("/api/statistics").param("year", "1999")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void defaultsToCurrentYearInService() throws Exception {
        var response = new StatisticsResponseDTO();
        response.setYear(java.time.Year.now(java.time.ZoneId.of("Europe/Berlin")).getValue());
        response.setUsers(List.of());
        when(service.getStatistics(isNull(), any())).thenReturn(response);
        mvc.perform(get("/api/statistics").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.year").value(response.getYear()));
        verify(service).getStatistics(isNull(), any());
    }
}
