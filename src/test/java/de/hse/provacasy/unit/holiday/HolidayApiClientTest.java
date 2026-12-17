package de.hse.provacasy.unit.holiday;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import de.hse.provacasy.holiday.HolidayApiClient;
import de.hse.provacasy.holiday.PublicHoliday;

class HolidayApiClientTest {

    private static final String URL = "https://feiertage-api.de/api/";
    private static final String RESPONSE = """
            {
              "Neujahrstag": {"datum":"2026-01-01","hinweis":""},
              "Heilige Drei Könige": {"datum":"2026-01-06","hinweis":""},
              "Gründonnerstag": {"datum":"2026-04-02","hinweis":"schulfrei"},
              "Karfreitag": {"datum":"2026-04-03","hinweis":""},
              "Ostermontag": {"datum":"2026-04-06","hinweis":""},
              "Tag der Arbeit": {"datum":"2026-05-01","hinweis":""},
              "Christi Himmelfahrt": {"datum":"2026-05-14","hinweis":""},
              "Pfingstmontag": {"datum":"2026-05-25","hinweis":""},
              "Fronleichnam": {"datum":"2026-06-04","hinweis":""},
              "Tag der Deutschen Einheit": {"datum":"2026-10-03","hinweis":""},
              "Reformationstag": {"datum":"2026-10-31","hinweis":"schulfrei"},
              "Allerheiligen": {"datum":"2026-11-01","hinweis":""},
              "Buß- und Bettag": {"datum":"2026-11-18","hinweis":"kirchlich"},
              "1. Weihnachtstag": {"datum":"2026-12-25","hinweis":""},
              "2. Weihnachtstag": {"datum":"2026-12-26","hinweis":""}
            }
            """;

    private HolidayApiClient client;
    private MockRestServiceServer server;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new HolidayApiClient(builder.build());
    }

    @Test
    void shouldImportBadenWuerttembergAndAddSpecialDays() {
        server.expect(requestTo(URL + "?jahr=2026&nur_land=BW"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(RESPONSE, MediaType.APPLICATION_JSON));
        List<LocalDate> dates = client.fetchHolidays(2026).stream()
                .map(PublicHoliday::getHolidayDate).toList();
        assertEquals(14, dates.size());
        assertEquals(LocalDate.of(2026, 1, 1), dates.getFirst());
        assertEquals(LocalDate.of(2026, 12, 31), dates.getLast());
        assertTrue(dates.contains(LocalDate.of(2026, 12, 24)));
        assertTrue(dates.contains(LocalDate.of(2026, 6, 4)));
        assertFalse(dates.contains(LocalDate.of(2026, 4, 2)));
        assertFalse(dates.contains(LocalDate.of(2026, 10, 31)));
        assertFalse(dates.contains(LocalDate.of(2026, 11, 18)));
        server.verify();
    }

    @Test
    void shouldRejectIncompleteResponse() {
        server.expect(requestTo(URL + "?jahr=2026&nur_land=BW"))
                .andRespond(withSuccess("{\"Neujahrstag\":{\"datum\":\"2026-01-01\"}}", MediaType.APPLICATION_JSON));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,
                assertThrows(ResponseStatusException.class, () -> client.fetchHolidays(2026)).getStatusCode());
        server.verify();
    }

    @Test
    void shouldReturnServiceUnavailableOnExternalFailure() {
        server.expect(requestTo(URL + "?jahr=2026&nur_land=BW"))
                .andRespond(withServerError());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE,
                assertThrows(ResponseStatusException.class, () -> client.fetchHolidays(2026)).getStatusCode());
        server.verify();
    }
}
