package io.github.pavelvoid.linktracker.scrapper.configuration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@ConditionalOnProperty(prefix = "spring.scheduling", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableScheduling
public class SchedulerConfiguration {}
