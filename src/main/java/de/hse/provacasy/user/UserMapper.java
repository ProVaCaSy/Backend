package de.hse.provacasy.user;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import de.hse.provacasy.dto.RoleDTO;
import de.hse.provacasy.dto.UserDTO;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface UserMapper {

    // Die Rolle kommt aus dem Token, nicht aus der Datenbank.
    @Mapping(target = "role", source = "role")
    UserDTO toDto(User user, RoleDTO role);
}
