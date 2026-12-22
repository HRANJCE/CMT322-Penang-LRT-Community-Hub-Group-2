package com.example.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Only the new private translation background worker uses scheduling. */
@Configuration
@EnableScheduling
public class FeedbackTranslationSchedulingConfig {
}
