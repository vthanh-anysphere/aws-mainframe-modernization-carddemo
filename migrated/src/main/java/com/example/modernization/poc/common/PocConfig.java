package com.example.modernization.poc.common;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PocConfig {

    /** CICS ASKTIME/FORMATTIME and FUNCTION CURRENT-DATE read this clock, so tests can pin it. */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
