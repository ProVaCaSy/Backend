package de.hse.provacasy.web.user;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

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

import de.hse.provacasy.dto.RoleDTO;
import de.hse.provacasy.dto.UserDTO;
import de.hse.provacasy.security.KeycloakJwtAuthenticationConverter;
import de.hse.provacasy.security.SecurityConfig;
import de.hse.provacasy.user.User;
import de.hse.provacasy.user.UserController;
import de.hse.provacasy.user.UserMapper;
import de.hse.provacasy.user.UserService;

// Web Test für GET /api/users?search=: Nur der Controller mit Spring Security, der Service ist ein Mock.
// Geprüft wird, wer suchen darf und wie die Antwort als JSON aussieht.
@WebMvcTest(
    value = UserController.class,
    properties = "app.cors.allowed-origins=http://localhost:5173"
)
@Import({ SecurityConfig.class, KeycloakJwtAuthenticationConverter.class })
class UserSearchControllerTest {

    private static final String SEARCH_URL = "/api/users";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserMapper userMapper;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @ParameterizedTest
    @ValueSource(strings = { "SECRETARIAT", "DEAN" })
    void managementShouldFindUsers(String role) throws Exception {
        User entity = new User(UUID.randomUUID(), "Klaus", "Jost", "jost@example.com");
        var dto = new UserDTO();
        dto.setId(entity.getId());
        dto.setFirstName("Klaus");
        dto.setLastName("Jost");
        dto.setEmail("jost@example.com");
        dto.setRole(RoleDTO.PROFESSOR);

        when(userService.searchFacultyMembers("jo")).thenReturn(List.of(entity));
        when(userMapper.toDto(entity, RoleDTO.PROFESSOR)).thenReturn(dto);

        mockMvc.perform(get(SEARCH_URL).param("search", "jo")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].first_name").value("Klaus"))
                .andExpect(jsonPath("$[0].last_name").value("Jost"))
                .andExpect(jsonPath("$[0].role").value("PROFESSOR"));
    }

    @Test
    void professorShouldNotSearchUsers() throws Exception {
        mockMvc.perform(get(SEARCH_URL).param("search", "jo")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_PROFESSOR"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(userService);
    }

    @Test
    void searchWithoutTokenShouldReturn401() throws Exception {
        mockMvc.perform(get(SEARCH_URL).param("search", "jo"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(userService, userMapper);
    }

    @Test
    void emptyResultShouldBeEmptyList() throws Exception {
        when(userService.searchFacultyMembers(any())).thenReturn(List.of());

        mockMvc.perform(get(SEARCH_URL).param("search", "xyz")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_DEAN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
