package de.hse.provacasy.unit.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import de.hse.provacasy.dto.RoleDTO;
import de.hse.provacasy.user.User;
import de.hse.provacasy.user.UserMapper;

class UserMapperTest {

    private final UserMapper mapper = Mappers.getMapper(UserMapper.class);

    @Test
    void mapsUserAndRole() {
        UUID id = UUID.randomUUID();
        User user = new User(id, "Max", "Mustermann", "max@example.com");

        var dto = mapper.toDto(user, RoleDTO.PROFESSOR);

        assertEquals(id, dto.getId());
        assertEquals("Max", dto.getFirstName());
        assertEquals("Mustermann", dto.getLastName());
        assertEquals("max@example.com", dto.getEmail());
        assertEquals(RoleDTO.PROFESSOR, dto.getRole());
    }

    @Test
    void mapsMissingRole() {
        User user = new User(UUID.randomUUID(), "Lisa", "Studentin", "lisa@example.com");

        var dto = mapper.toDto(user, null);

        assertNull(dto.getRole());
    }
}
