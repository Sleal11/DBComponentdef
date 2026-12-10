package com.dbcomponent.integration;

import com.dbcomponent.api.ConnectionConfig;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

class SQLiteComponentTest extends AbstractDBComponentTest {

    @TempDir
    Path tempDir;

    @Override
    protected ConnectionConfig validConfig() {
        return ConnectionConfig.builder("sqlite").database(tempDir.resolve("test.db").toString()).build();
    }

    @Override
    protected ConnectionConfig failingConfig() {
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
