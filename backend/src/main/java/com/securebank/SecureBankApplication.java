package com.securebank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Gün 8: Spring Boot giriş noktası.
 *
 * <p>{@code @SpringBootApplication} = {@code @Configuration} + {@code @EnableAutoConfiguration} + {@code @ComponentScan}.
 * Component scan bu sınıfın paketinden ({@code com.securebank}) aşağı doğru tarar; bu yüzden sınıf kök pakette.
 *
 * <p>Çalıştırma: {@code docker compose up -d} → {@code mvn spring-boot:run -Dspring-boot.run.profiles=dev}
 */
@SpringBootApplication
public class SecureBankApplication {

    public static void main(String[] args) {
        SpringApplication.run(SecureBankApplication.class, args);
    }
}
