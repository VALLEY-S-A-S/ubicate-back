package com.valley.ubicate;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import java.util.TimeZone;

@SpringBootApplication
@EnableScheduling
public class UbicateBackApplication {

    public static void main(String[] args) {
        // @juan david - toda fecha/hora generada por el backend usa hora de Colombia.
        TimeZone.setDefault(TimeZone.getTimeZone("America/Bogota"));
        SpringApplication.run(UbicateBackApplication.class, args);
    }
}