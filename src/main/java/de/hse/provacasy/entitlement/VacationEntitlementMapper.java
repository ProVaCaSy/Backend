package de.hse.provacasy.entitlement;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import de.hse.provacasy.dto.VacationEntitlementDTO;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface VacationEntitlementMapper {

    // userId aus dem Schlüssel, damit der User nicht extra geladen wird.
    @Mapping(target = "userId", source = "id.userId")
    VacationEntitlementDTO toDto(VacationEntitlement entitlement);
}
