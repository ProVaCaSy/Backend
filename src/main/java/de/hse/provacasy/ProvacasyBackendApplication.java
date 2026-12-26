package de.hse.provacasy;

import org.openapitools.configuration.EnumConverterConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

// Der Generator legt die Enum-Converter in ein eigenes Paket, das der Component Scan nicht erfasst.
@SpringBootApplication
@Import(EnumConverterConfiguration.class)
public class ProvacasyBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(ProvacasyBackendApplication.class, args);
	}

}
