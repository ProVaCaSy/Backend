package de.hs_esslingen.provacasy_backend.absence;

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

import de.hs_esslingen.provacasy_backend.dto.AbsenceUpdateRequest;
import de.hs_esslingen.provacasy_backend.exception.AbsenceOverlapException;
import de.hs_esslingen.provacasy_backend.exception.InvalidRequestException;
import de.hs_esslingen.provacasy_backend.exception.ResourceNotFoundException;
import de.hs_esslingen.provacasy_backend.security.SecurityConfig;
import de.hs_esslingen.provacasy_backend.security.KeycloakJwtAuthenticationConverter;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AbsenceController.class)
@Import({
    SecurityConfig.class,
    KeycloakJwtAuthenticationConverter.class
})
class AbsenceUpdateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AbsenceService absenceService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static final Long ABSENCE_ID = 42L;

    private static final String VALID_REQUEST = """
            {
                "start_date": "2026-12-01",
                "end_date": "2026-12-07",
                "title": "Updated vacation"
            }
            """;

    @ParameterizedTest
    @ValueSource(strings = {
        "PROFESSOR", "SECRETARIAT", "DEAN"
    })
    void shouldUpdateAbsence(String role) throws Exception {

        var dto =
                new de.hs_esslingen.provacasy_backend.dto.Absence();

        dto.setId(ABSENCE_ID);
        dto.setTitle("Updated vacation");
        dto.setVersion(1);

        when(absenceService.updateAbsence(
                eq(ABSENCE_ID),
                any(AbsenceUpdateRequest.class),
                any(JwtAuthenticationToken.class)))
                .thenReturn(dto);

        mockMvc.perform(put("/api/absences/42")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST)
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_" + role))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.title")
                        .value("Updated vacation"))
                .andExpect(jsonPath("$.version").value(1));

        verify(absenceService).updateAbsence(
                eq(ABSENCE_ID),
                any(AbsenceUpdateRequest.class),
                any(JwtAuthenticationToken.class));
    }

    @Test
    void shouldReturnConflictForOverlappingAbsence()
            throws Exception {

        when(absenceService.updateAbsence(
                eq(ABSENCE_ID),
                any(AbsenceUpdateRequest.class),
                any(JwtAuthenticationToken.class)))
                .thenThrow(new AbsenceOverlapException(
                        "The absence overlaps with an existing absence."
                ));

        mockMvc.perform(put("/api/absences/42")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST)
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void shouldReturnConflictForConcurrentUpdate()
            throws Exception {

        when(absenceService.updateAbsence(
                eq(ABSENCE_ID),
                any(AbsenceUpdateRequest.class),
                any(JwtAuthenticationToken.class)))
                .thenThrow(new OptimisticLockingFailureException(
                        "The absence was modified concurrently."
                ));

        mockMvc.perform(put("/api/absences/42")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST)
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void shouldReturnForbiddenForInsufficientPermission()
            throws Exception {

        when(absenceService.updateAbsence(
                eq(ABSENCE_ID),
                any(AbsenceUpdateRequest.class),
                any(JwtAuthenticationToken.class)))
                .thenThrow(new AccessDeniedException(
                        "You may only modify your own absences."
                ));

        mockMvc.perform(put("/api/absences/42")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST)
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void shouldReturnNotFoundForUnknownAbsence()
            throws Exception {

        when(absenceService.updateAbsence(
                eq(ABSENCE_ID),
                any(AbsenceUpdateRequest.class),
                any(JwtAuthenticationToken.class)))
                .thenThrow(new ResourceNotFoundException(
                        "Absence with ID 42 was not found."
                ));

        mockMvc.perform(put("/api/absences/42")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST)
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldRejectInvalidDateRange() throws Exception {

        String request = """
                {
                    "start_date": "2026-12-07",
                    "end_date": "2026-12-01",
                    "title": "Vacation"
                }
                """;

        when(absenceService.updateAbsence(
                eq(ABSENCE_ID),
                any(AbsenceUpdateRequest.class),
                any(JwtAuthenticationToken.class)))
                .thenThrow(new InvalidRequestException(
                        "End date must not be before start date."
                ));

        mockMvc.perform(put("/api/absences/42")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request)
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldRejectMissingRequiredDates() throws Exception {

        String request = """
                {
                    "title": "Updated vacation"
                }
                """;

        mockMvc.perform(put("/api/absences/42")
                .contentType(MediaType.APPLICATION_JSON)
                .content(request)
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(absenceService);
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {

        mockMvc.perform(put("/api/absences/42")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(absenceService);
    }

    @Test
    void shouldRejectStudent() throws Exception {

        mockMvc.perform(put("/api/absences/42")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST)
                .with(jwt().authorities(
                        new SimpleGrantedAuthority("ROLE_STUDENT"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(absenceService);
    }
}