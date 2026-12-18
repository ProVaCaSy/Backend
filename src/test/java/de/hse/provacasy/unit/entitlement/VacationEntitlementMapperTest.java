package de.hse.provacasy.unit.entitlement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import de.hse.provacasy.entitlement.VacationEntitlement;
import de.hse.provacasy.entitlement.VacationEntitlementMapper;
import de.hse.provacasy.user.User;

class VacationEntitlementMapperTest {

    private final VacationEntitlementMapper mapper = Mappers.getMapper(VacationEntitlementMapper.class);

    @Test
    void mapsAllFields() {
        UUID userId = UUID.randomUUID();
        User user = new User(userId, "Max", "Mustermann", "max@example.com");
        VacationEntitlement entitlement = new VacationEntitlement(user, (short) 2026, (short) 28);

        var dto = mapper.toDto(entitlement);

        assertEquals(userId, dto.getUserId());
        assertEquals(2026, dto.getYear());
        assertEquals(28, dto.getDays());
    }

    @Test
    void mapsNull() {
        assertNull(mapper.toDto(null));
    }
}
