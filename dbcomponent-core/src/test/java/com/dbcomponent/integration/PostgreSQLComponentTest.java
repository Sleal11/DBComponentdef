package com.dbcomponent.integration;

import com.dbcomponent.api.ConnectionConfig;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;

/**
 * Ejecuta todas las pruebas comunes contra PostgreSQL.
 *
 * <p>Necesita un servidor. Los datos de conexión se leen de variables de entorno; si
 * {@code DBCOMP_PG_HOST} no está definida, estas pruebas se <b>omiten</b> (no fallan):</p>
 * <pre>
 * DBCOMP_PG_HOST=localhost  DBCOMP_PG_PORT=5432  DBCOMP_PG_DB=dbcomponent_test
 * DBCOMP_PG_USER=dbcomp     DBCOMP_PG_PASSWORD=dbcomp
 * </pre>
 */
class PostgreSQLComponentTest extends AbstractDBComponentTest {

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    @BeforeAll
    static void requireServer() {
        Assumptions.assumeTrue(System.getenv("DBCOMP_PG_HOST") != null,
                "DBCOMP_PG_HOST no definida: se omiten las pruebas de PostgreSQL");
    }

    @Override
    protected ConnectionConfig validConfig() {
        return ConnectionConfig.builder("postgresql")
                .host(env("DBCOMP_PG_HOST", "localhost"))
                .port(Integer.valueOf(env("DBCOMP_PG_PORT", "5432")))
                .database(env("DBCOMP_PG_DB", "dbcomponent_test"))
                .username(env("DBCOMP_PG_USER", "postgres"))
                .password(env("DBCOMP_PG_PASSWORD", ""))
                .build();
    }

    @Override
    protected ConnectionConfig failingConfig() {
        // Credenciales incorrectas contra el mismo servidor.
        return ConnectionConfig.builder("postgresql")
                .host(env("DBCOMP_PG_HOST", "localhost"))
                .port(Integer.valueOf(env("DBCOMP_PG_PORT", "5432")))
                .database(env("DBCOMP_PG_DB", "dbcomponent_test"))
                .username(env("DBCOMP_PG_USER", "postgres"))
                .password("contraseña-incorrecta")
                .build();
    }

    @Override
    protected String expectedDatabaseType() {
        return "postgresql";
    }

    @Override
    protected String expectedProductName() {
        return "PostgreSQL";
    }
}
