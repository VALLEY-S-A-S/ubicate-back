package com.valley.ubicate.service;
import java.time.Clock;
import org.springframework.context.annotation.*;
@Configuration
public class AccountClockConfig {
    @Bean public Clock accountClock() { return Clock.systemDefaultZone(); }
}
