package de.hse.provacasy.holiday;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import de.hse.provacasy.dto.PublicHolidayDTO;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface PublicHolidayMapper {

    @Mapping(target = "date", source = "holidayDate")
    PublicHolidayDTO toDto(PublicHoliday holiday);

    PublicHolidayDTO toCachedDto(PublicHolidayService.Holiday holiday);

    List<PublicHolidayDTO> toDtoList(List<PublicHoliday> holidays);
}
