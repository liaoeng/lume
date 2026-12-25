package io.lume.framework.web;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Explicit CORS configuration (never defaults to wildcard origins in production).
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "lume.cors")
public class CorsProperties {

    private List<String> allowedOrigins = List.of("http://localhost:5173");
}
