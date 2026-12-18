package de.hse.provacasy.web.holiday;

import java.time.LocalDate;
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

import de.hse.provacasy.holiday.PublicHolidayController;
import de.hse.provacasy.holiday.PublicHolidayMapperImpl;
import de.hse.provacasy.holiday.PublicHolidayService;
import de.hse.provacasy.security.KeycloakJwtAuthenticationConverter;
import de.hse.provacasy.security.SecurityConfig;

@WebMvcTest(PublicHolidayController.class)
@Import({SecurityConfig.class, KeycloakJwtAuthenticationConverter.class, PublicHolidayMapperImpl.class})
class PublicHolidayControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private PublicHolidayService service;
    @MockitoBean private JwtDecoder jwtDecoder;

    @ParameterizedTest
    @ValueSource(strings = {"PROFESSOR", "SECRETARIAT", "DEAN"})
    void shouldAllowFacultyRoles(String role) throws Exception {
        when(service.getHolidays(2026)).thenReturn(List.of(
                new PublicHolidayService.Holiday(LocalDate.of(2026, 12, 24), "Heiligabend")));
        mockMvc.perform(get("/api/public-holidays").param("year", "2026")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].date").value("2026-12-24"))
                .andExpect(jsonPath("$[0].name").value("Heiligabend"));
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(get("/api/public-holidays")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectStudent() throws Exception {
        mockMvc.perform(get("/api/public-holidays").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    void shouldRejectInvalidYear() throws Exception {
        mockMvc.perform(get("/api/public-holidays").param("year", "1999")
                .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
