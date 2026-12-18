package de.hse.provacasy.web.absence;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;


import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import de.hse.provacasy.absence.AbsenceController;
import de.hse.provacasy.absence.AbsenceService;
import de.hse.provacasy.exception.ResourceNotFoundException;
import de.hse.provacasy.security.KeycloakJwtAuthenticationConverter;
import de.hse.provacasy.security.SecurityConfig;

@WebMvcTest(AbsenceController.class)
@Import({
    SecurityConfig.class,
    KeycloakJwtAuthenticationConverter.class
})
class AbsenceDeleteControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AbsenceService absenceService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final Long ABSENCE_ID = 42L;

    @ParameterizedTest
    @ValueSource(strings = {
        "PROFESSOR", "SECRETARIAT", "DEAN"
    })
    void shouldDeleteAbsence(String role) throws Exception {

        mockMvc.perform(delete("/api/absences/42")
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_" + role))))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(absenceService).deleteAbsence(
                eq(ABSENCE_ID),
                any(JwtAuthenticationToken.class));
    }

    @Test
    void shouldReturnForbiddenForInsufficientPermission()
            throws Exception {

        doThrow(new AccessDeniedException(
                "You may only delete your own absences."))
                .when(absenceService)
                .deleteAbsence(
                        eq(ABSENCE_ID),
                        any(JwtAuthenticationToken.class));

        mockMvc.perform(delete("/api/absences/42")
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void shouldReturnNotFoundForUnknownAbsence()
            throws Exception {

        doThrow(new ResourceNotFoundException(
                "Absence with ID 42 was not found."))
                .when(absenceService)
                .deleteAbsence(
                        eq(ABSENCE_ID),
                        any(JwtAuthenticationToken.class));

        mockMvc.perform(delete("/api/absences/42")
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldReturnConflictForConcurrentModification()
            throws Exception {

        doThrow(new OptimisticLockingFailureException(
                "The absence was modified concurrently."))
                .when(absenceService)
                .deleteAbsence(
                        eq(ABSENCE_ID),
                        any(JwtAuthenticationToken.class));

        mockMvc.perform(delete("/api/absences/42")
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {

        mockMvc.perform(delete("/api/absences/42"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(absenceService);
    }

    @Test
    void shouldRejectStudent() throws Exception {

        mockMvc.perform(delete("/api/absences/42")
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(absenceService);
    }
}
