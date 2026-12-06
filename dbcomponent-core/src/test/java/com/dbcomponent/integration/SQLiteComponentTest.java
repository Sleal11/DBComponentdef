package com.dbcomponent.integration;

import com.dbcomponent.api.ConnectionConfig;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

/**
 * Ejecuta todas las pruebas comunes contra SQLite, usando un archivo temporal por prueba.
 */
class SQLiteComponentTest extends AbstractDBComponentTest {

    @TempDir
    Path tempDir;

    @Override
    protected ConnectionConfig validConfig() {
        return ConnectionConfig.builder("sqlite").database(tempDir.resolve("test.db").toString()).build();
    }

    @Override
    protected ConnectionConfig failingConfig() {
        // La carpeta no existe: el adaptador lo detecta antes de intentar abrir el archivo.
        return ConnectionConfig.builder("sqlite")
                .database(tempDir.resolve("no-existe").resolve("test.db").toString()).build();
    }

    @Override
    protected String expectedDatabaseType() {
        return "sqlite";
    }

    @Override
    protected String expectedProductName() {
        return "SQLite";
    }
}
