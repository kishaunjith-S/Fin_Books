package com.finbooks.health;

import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Answers "is the backend up?" so the frontend, developers and (later)
 * deployment tools can check the server without touching business data.
 */
@RestController
public class HealthController {

    private final String applicationName;

    // Spring calls this constructor when it creates the controller and
    // fills in the value of spring.application.name from application.properties.
    public HealthController(@Value("${spring.application.name}") String applicationName) {
        this.applicationName = applicationName;
    }

    @GetMapping("/api/health")
    public HealthResponse health() {
        return new HealthResponse("UP", applicationName, Instant.now());
    }
}
