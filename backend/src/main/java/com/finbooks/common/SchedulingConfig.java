package com.finbooks.common;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on @Scheduled methods (the nightly clean-up, forgetting idle rate-limit entries).
 * finbooks.scheduling.enabled=false switches them off, for tests that must not have a job
 * deleting rows under them.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "finbooks.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
