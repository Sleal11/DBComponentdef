package com.subastas.servidor;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import org.junit.jupiter.api.Assumptions;

import java.nio.file.Path;

/**
 * Configuraciones de base de datos para las pruebas del servidor.
 *
 * <p>PostgreSQL usa una base propia ({@code subastas_test} por defecto) para no mezclar sus tablas
 * con las de las pruebas del componente, que también tienen una tabla {@code usuarios}. Se activa
 * con las mismas variables que las pruebas del componente ({@code DBCOMP_PG_*}); la base se puede
 * cambiar con {@code SUBASTAS_PG_DB}.</p>
 */
public final class BasesDePrueba {

    private BasesDePrueba() {
    }

    /**
     * @param carpeta carpeta temporal de la prueba
     * @return SQLite en un archivo nuevo
     */
    public static ConnectionConfig sqlite(Path carpeta) {
        return ConnectionConfig.builder("sqlite").database(carpeta.resolve("subastas.db").toString()).build();
    }

    /** Omite la prueba si no hay servidor PostgreSQL configurado. */
    public static void exigirPostgresql() {
        Assumptions.assumeTrue(System.getenv("DBCOMP_PG_HOST") != null,
                "DBCOMP_PG_HOST no definida: se omiten las pruebas de PostgreSQL");
    }

    /**
     * @return PostgreSQL según las variables de entorno
     */
    public static ConnectionConfig postgresql() {
        return ConnectionConfig.builder("postgresql")
                .host(env("DBCOMP_PG_HOST", "localhost"))
                .port(Integer.valueOf(env("DBCOMP_PG_PORT", "5432")))
                .database(env("SUBASTAS_PG_DB", "subastas_test"))
                .username(env("DBCOMP_PG_USER", "postgres"))
                .password(env("DBCOMP_PG_PASSWORD", ""))
                .build();
    }

    /**
     * Borra las tablas del simulacro (en orden inverso a sus claves foráneas).
     *
     * @param db componente conectado
     */
    public static void borrarTablas(DBComponent db) {
        db.executeUpdate("DROP TABLE IF EXISTS pujas");
        db.executeUpdate("DROP TABLE IF EXISTS subastas");
        db.executeUpdate("DROP TABLE IF EXISTS usuarios");
    }

    private static String env(String nombre, String porDefecto) {
        String valor = System.getenv(nombre);
        return valor == null || valor.isBlank() ? porDefecto : valor;
    }
}
