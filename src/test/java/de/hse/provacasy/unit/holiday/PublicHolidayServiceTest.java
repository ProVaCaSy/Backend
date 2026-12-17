package de.hse.provacasy.unit.holiday;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import de.hse.provacasy.config.CacheConfig;
import de.hse.provacasy.exception.InvalidRequestException;
import de.hse.provacasy.holiday.PublicHoliday;
import de.hse.provacasy.holiday.PublicHolidayService;
import de.hse.provacasy.holiday.PublicHolidayYearLoader;

class PublicHolidayServiceTest {

    @Test
    void shouldCacheEachYearSeparately() {
        PublicHolidayYearLoader loader = mock(PublicHolidayYearLoader.class);
        when(loader.load(2026)).thenReturn(List.of(new PublicHoliday(LocalDate.of(2026, 1, 1), "Neujahr")));
        when(loader.load(2027)).thenReturn(List.of(new PublicHoliday(LocalDate.of(2027, 1, 1), "Neujahr")));
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(PublicHolidayYearLoader.class, () -> loader);
            context.register(CacheConfig.class, PublicHolidayService.class);
            context.refresh();
            PublicHolidayService service = context.getBean(PublicHolidayService.class);
            assertEquals(service.getHolidays(2026), service.getHolidays(2026));
            assertEquals(LocalDate.of(2027, 1, 1), service.getHolidays(2027).getFirst().date());
            verify(loader, times(1)).load(2026);
            verify(loader, times(1)).load(2027);
        }
    }

    @Test
    void shouldRejectInvalidYear() {
        assertThrows(InvalidRequestException.class, () -> PublicHolidayService.resolveYear(1999));
        assertThrows(InvalidRequestException.class, () -> PublicHolidayService.resolveYear(10000));
    }
}
