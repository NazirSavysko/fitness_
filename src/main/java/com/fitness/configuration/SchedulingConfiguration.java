package com.fitness.configuration;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on the background jobs of docs/21 §21.6. The schedules themselves belong to the modules
 * that own the data; this only switches the mechanism on.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class SchedulingConfiguration {
}
