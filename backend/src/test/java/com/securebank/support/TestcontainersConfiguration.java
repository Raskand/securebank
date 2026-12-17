package com.securebank.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Gün 16: testler için gerçek PostgreSQL ve Redis, Docker konteynerinde (Testcontainers).
 *
 * <p>{@code @ServiceConnection}: Spring Boot konteynerin rastgele portunu, kullanıcı adını ve şifresini okuyup
 * {@code JdbcConnectionDetails} / {@code DataRedisConnectionDetails} bean'leri üretir. Bunlar {@code spring.datasource.*}
 * ayarlarının ÖNÜNE geçer: CI'daki {@code DB_URL} ortam değişkeni olsa bile test konteynere bağlanır. Redis'in ayrı bir
 * Testcontainers modülü yok; {@code name = "redis"} Boot'a bu genel konteynerin Redis olduğunu söyler.
 *
 * <p>Bean olarak tanımlı konteynerleri Spring başlatır/durdurur. Aynı yapılandırmayı kullanan test sınıfları aynı
 * uygulama bağlamını (ve aynı konteynerleri) paylaşır: Spring test bağlam önbelleği. Ana sürümler üretimle aynı (docker
 * compose: postgres:16, redis:7); "testte çalıştı, üretimde çalışmadı" farkı daralsın.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:16-alpine");
    }

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer<?> redis() {
        return new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    }
}
