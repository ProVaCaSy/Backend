package de.hs_esslingen.provacasy_backend.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Konfiguriert den lokalen Feiertags-Cache und den HTTP-Client
 * für die Kommunikation mit der externen Feiertags-API.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    // Verwaltet bereits geladene Feiertagsjahre im Arbeitsspeicher
    @Bean
    public CacheManager cacheManager() {
        return new ConcurrentMapCacheManager("publicHolidays");
    }

    // Konfiguriert begrenzte Wartezeiten für externe API-Anfragen.
    @Bean
    public RestClient holidayRestClient() {

        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5)).build();

        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(client);
        
        factory.setReadTimeout(Duration.ofSeconds(10));
        return RestClient.builder().requestFactory(factory).build();
    }
}
