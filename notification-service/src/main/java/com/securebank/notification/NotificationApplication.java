package com.securebank.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Gün 18: bildirim servisi (ayrı süreç, ayrı deploy). Bank-service'e HTTP ile değil, Kafka olayıyla bağlı. */
@SpringBootApplication
public class NotificationApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationApplication.class, args);
    }
}
