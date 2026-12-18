package de.hse.provacasy.absence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import de.hse.provacasy.dto.AbsenceDTO;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface AbsenceMapper {

    @Mapping(target = "userId", source = "user.id")
    @Mapping(target = "userFirstName", source = "user.firstName")
    @Mapping(target = "userLastName", source = "user.lastName")
    @Mapping(target = "createdFrom", source = "createdFrom.id")
    @Mapping(target = "updatedFrom", source = "updatedFrom.id")
    AbsenceDTO toDto(Absence absence);

    List<AbsenceDTO> toDtoList(List<Absence> absences);

    // Zeitstempel in UTC, die Zeitzone wählt der Client.
    default OffsetDateTime toOffsetDateTime(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
