package com.eventqr.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling   // LoginAttemptService.cleanup
public class EventQrApplication {

    public static void main(String[] args) {
        SpringApplication.run(EventQrApplication.class, args);
    }
}
