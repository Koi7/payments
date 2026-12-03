package com.example.banking.support;

import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Единственный контейнер PostgreSQL 15, общий для всех интеграционных тестов
 * в JVM.
 *
 * <p>Контейнер запускается один раз при первой загрузке класса и остаётся
 * работать до завершения тестовой JVM; процесс Ryuk из Testcontainers удаляет
 * его при остановке.</p>
 */
public final class PostgresTestContainer {

    private static final PostgreSQLContainer<?> INSTANCE =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:15-alpine"))
                    .withDatabaseName("banking_test")
                    .withUsername("banking")
                    .withPassword("banking");

    static {
        INSTANCE.start();
    }

    private PostgresTestContainer() {
    }

    public static PostgreSQLContainer<?> getInstance() {
        return INSTANCE;
    }
}
