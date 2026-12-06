package com.dbcomponent.integration;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.exception.ConnectionException;
import com.dbcomponent.core.DBComponentFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas de integración comunes a todos los gestores.
 *
 * <p>Cada subclase solo aporta la configuración de conexión de su gestor; los casos de prueba se
 * heredan, de modo que todo se verifica igual en PostgreSQL y en SQLite.</p>
 */
abstract class AbstractDBComponentTest {

    protected DBComponent db;

    /** @return configuración válida para el gestor probado */
    protected abstract ConnectionConfig validConfig();

    /** @return configuración con la que la conexión debe fallar */
    protected abstract ConnectionConfig failingConfig();

    /** @return identificador esperado del gestor */
    protected abstract String expectedDatabaseType();

    @BeforeEach
    void connectAndCreateSchema() {
        db = DBComponentFactory.create();
        db.connect(validConfig());
        dropSchema();
        createSchema();
    }

    @AfterEach
    void cleanUp() {
        if (db.isConnected()) {
            if (isTransactionActiveSafe()) {
                db.rollback();
            }
            dropSchema();
        }
        db.close();
    }

    /** Las etapas posteriores crean aquí las tablas de prueba. */
    protected void createSchema() {
    }

    /** Las etapas posteriores borran aquí las tablas de prueba. */
    protected void dropSchema() {
    }

    private boolean isTransactionActiveSafe() {
        try {
            return db.isTransactionActive();
        } catch (UnsupportedOperationException e) {
            return false;
        }
    }

    // ================================================================= Conexión / desconexión

    @Test
    void connectsAndDisconnects() {
        assertTrue(db.isConnected());
        db.disconnect();
        assertFalse(db.isConnected());
        db.connect(validConfig());
        assertTrue(db.isConnected());
    }

    @Test
    void disconnectIsIdempotent() {
        db.disconnect();
        assertDoesNotThrow(db::disconnect);
        assertFalse(db.isConnected());
    }

    @Test
    void connectingTwiceFails() {
        ConnectionException e = assertThrows(ConnectionException.class, () -> db.connect(validConfig()));
        assertTrue(e.getMessage().contains("Ya existe una conexión activa"));
        assertTrue(db.isConnected(), "la conexión original sigue activa");
    }

    @Test
    void failedConnectionReportsConnectionException() {
        db.disconnect();
        ConnectionException e = assertThrows(ConnectionException.class, () -> db.connect(failingConfig()));
        assertTrue(e.getMessage().length() > 10, "mensaje descriptivo: " + e.getMessage());
        assertFalse(db.isConnected());
    }

    @Test
    void supportedDatabasesIncludeThisOne() {
        assertTrue(db.getSupportedDatabases().stream().anyMatch(d -> d.id().equals(expectedDatabaseType())));
    }

    @Test
    void closeDisconnects() {
        db.close();
        assertFalse(db.isConnected());
    }

    @Test
    void reconnectAfterFailureWorks() {
        db.disconnect();
        assertThrows(ConnectionException.class, () -> db.connect(failingConfig()));
        db.connect(validConfig());
        assertTrue(db.isConnected());
        assertEquals(true, db.isConnected());
    }
}
