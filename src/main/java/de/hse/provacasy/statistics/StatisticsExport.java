package de.hse.provacasy.statistics;

import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;

public record StatisticsExport(Resource content, String filename, MediaType contentType) {
}
