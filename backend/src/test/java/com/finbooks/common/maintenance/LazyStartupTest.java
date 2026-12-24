package com.finbooks.common.maintenance;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTaskHolder;

/**
 * The free host creates beans only when first used (ADR 015). NightlyCleanup is a bean nobody
 * asks for, so it might never be created and its job never run. Spring Boot prevents that: its
 * ScheduledBeanLazyInitializationExcludeFilter creates beans with @Scheduled methods at startup
 * anyway. This test makes sure it stays that way.
 */
@SpringBootTest(properties = "spring.main.lazy-initialization=true")
class LazyStartupTest {

    @Autowired
    private ScheduledTaskHolder scheduledTasks;

    @Test
    void theNightlyCleanupIsScheduledEvenWhenBeansAreCreatedLazily() {
        assertThat(scheduledTasks.getScheduledTasks())
                .extracting(task -> task.getTask())
                .filteredOn(CronTask.class::isInstance)
                .map(task -> ((CronTask) task).getExpression() + " " + task.getRunnable())
                .anySatisfy(line -> assertThat(line).startsWith("0 30 3 * * * ").contains("NightlyCleanup.run"));
    }
}
