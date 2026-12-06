package com.dbcomponent.integration;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.QueryResult;
import com.dbcomponent.api.metadata.ColumnMetadata;
import com.dbcomponent.api.metadata.DatabaseInfo;
import com.dbcomponent.api.metadata.ForeignKeyMetadata;
import com.dbcomponent.api.metadata.TableMetadata;
import com.dbcomponent.api.exception.ConnectionException;
import com.dbcomponent.api.exception.MetadataException;
import com.dbcomponent.api.exception.NamedQueryException;
import com.dbcomponent.api.exception.QueryExecutionException;
import com.dbcomponent.api.exception.TransactionException;
import com.dbcomponent.core.DBComponentFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    /** @return nombre del producto que informa DatabaseMetaData */
    protected abstract String expectedProductName();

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

    /** Crea las tablas de prueba (SQL válido en ambos gestores). */
    protected void createSchema() {
        db.executeUpdate("CREATE TABLE usuarios (id INTEGER PRIMARY KEY, nombre VARCHAR(100) NOT NULL, "
                + "email VARCHAR(150))");
        db.executeUpdate("CREATE TABLE pedidos (id INTEGER PRIMARY KEY, "
                + "usuario_id INTEGER NOT NULL REFERENCES usuarios(id), total DECIMAL(10,2))");
    }

    /** Borra las tablas de prueba. */
    protected void dropSchema() {
        db.executeUpdate("DROP TABLE IF EXISTS pedidos");
        db.executeUpdate("DROP TABLE IF EXISTS usuarios");
    }

    protected int countUsers() {
        return ((Number) db.executeQuery("SELECT COUNT(*) FROM usuarios").getValue(0, 0)).intValue();
    }

    protected void insertUser(int id, String name) {
        db.executeUpdate("INSERT INTO usuarios (id, nombre, email) VALUES (?, ?, ?)", id, name, name + "@correo.com");
    }

    private boolean isTransactionActiveSafe() {
        return db.isTransactionActive();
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

    // ================================================================= Consultas SQL

    @Test
    void insertsAndQueriesWithParameters() {
        assertEquals(1, db.executeUpdate("INSERT INTO usuarios (id, nombre, email) VALUES (?, ?, ?)",
                1, "Ana", "ana@correo.com"));
        insertUser(2, "Luis");

        QueryResult result = db.executeQuery("SELECT id, nombre, email FROM usuarios WHERE id = ?", 1);
        assertTrue(result.isResultSet());
        assertEquals(List.of("id", "nombre", "email"), result.columnNames());
        assertEquals(1, result.getRowCount());
        assertEquals("Ana", result.getValue(0, "nombre"));
        assertEquals(1, ((Number) result.getValue(0, "id")).intValue());
    }

    @Test
    void updateReturnsAffectedRows() {
        insertUser(1, "Ana");
        insertUser(2, "Luis");
        assertEquals(2, db.executeUpdate("UPDATE usuarios SET email = ?", "x@correo.com"));
        assertEquals(0, db.executeUpdate("DELETE FROM usuarios WHERE id = ?", 99));
    }

    @Test
    void genericExecuteDetectsKindOfStatement() {
        QueryResult count = db.execute("INSERT INTO usuarios (id, nombre) VALUES (?, ?)", 1, "Ana");
        assertFalse(count.isResultSet());
        assertEquals(1, count.updateCount());

        QueryResult rows = db.execute("SELECT nombre FROM usuarios");
        assertTrue(rows.isResultSet());
        assertEquals("Ana", rows.getValue(0, 0));
    }

    @Test
    void nullValuesRoundTrip() {
        db.executeUpdate("INSERT INTO usuarios (id, nombre, email) VALUES (?, ?, ?)", 1, "Ana", null);
        assertNull(db.executeQuery("SELECT email FROM usuarios WHERE id = ?", 1).getValue(0, 0));
    }

    @Test
    void parametersPreventSqlInjection() {
        insertUser(1, "Ana");
        String attack = "' OR '1'='1";
        QueryResult result = db.executeQuery("SELECT * FROM usuarios WHERE nombre = ?", attack);
        assertEquals(0, result.getRowCount(), "el texto se trata como dato, no como SQL");

        db.executeUpdate("INSERT INTO usuarios (id, nombre) VALUES (?, ?)", 2, "x'); DROP TABLE usuarios; --");
        assertEquals(2, countUsers(), "la tabla sigue existiendo");
    }

    @Test
    void wrongParameterCountFailsClearly() {
        QueryExecutionException e = assertThrows(QueryExecutionException.class,
                () -> db.executeQuery("SELECT * FROM usuarios WHERE id = ? AND nombre = ?", 1));
        assertTrue(e.getMessage().contains("espera 2 parámetro(s) pero se recibieron 1"), e.getMessage());
    }

    @Test
    void invalidSqlThrowsQueryExecutionException() {
        QueryExecutionException e = assertThrows(QueryExecutionException.class,
                () -> db.executeQuery("SELEC * FROM usuarios"));
        assertEquals("SELEC * FROM usuarios", e.getSql());
        assertTrue(e.getCause() instanceof java.sql.SQLException, "conserva la causa JDBC");

        assertThrows(QueryExecutionException.class, () -> db.executeQuery("SELECT * FROM tabla_inexistente"));
        assertThrows(QueryExecutionException.class, () -> db.executeQuery("   "));
    }

    @Test
    void constraintsAreEnforced() {
        insertUser(1, "Ana");
        assertThrows(QueryExecutionException.class, () -> insertUser(1, "Duplicado"), "clave primaria");
        assertThrows(QueryExecutionException.class,
                () -> db.executeUpdate("INSERT INTO pedidos (id, usuario_id) VALUES (?, ?)", 1, 999),
                "clave foránea (en SQLite requiere PRAGMA foreign_keys = ON)");
        assertThrows(QueryExecutionException.class,
                () -> db.executeUpdate("INSERT INTO usuarios (id, nombre) VALUES (?, ?)", 5, null), "NOT NULL");
    }

    @Test
    void queryWithoutConnectionFails() {
        db.disconnect();
        ConnectionException e = assertThrows(ConnectionException.class, () -> db.executeQuery("SELECT 1"));
        assertTrue(e.getMessage().contains("No hay conexión activa"));
        db.connect(validConfig());
    }

    // ================================================================= Named queries

    private void loadTestQueries() {
        try (InputStream in = getClass().getResourceAsStream("/Queries.json")) {
            db.loadNamedQueries(in);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void executesNamedQueries() {
        loadTestQueries();
        assertTrue(db.getNamedQueryNames().contains("buscarUsuario"));
        assertEquals(3, db.getNamedQueryParameterCount("insertarUsuario"));

        assertEquals(1, db.executeNamedUpdate("insertarUsuario", 1, "Ana", "ana@correo.com"));
        db.executeNamedUpdate("insertarUsuario", 2, "Luis", null);

        QueryResult one = db.executeNamedQuery("buscarUsuario", 2);
        assertEquals("Luis", one.getValue(0, "nombre"));
        assertEquals(2, db.executeNamedQuery("listarUsuarios").getRowCount());
        assertEquals(2, ((Number) db.executeNamed("contarUsuarios").getValue(0, "total")).intValue());
        assertEquals(1, db.executeNamed("eliminarUsuario", 1).updateCount());
    }

    @Test
    void unknownNamedQueryFails() {
        loadTestQueries();
        NamedQueryException e = assertThrows(NamedQueryException.class, () -> db.executeNamedQuery("noExiste"));
        assertTrue(e.getMessage().contains("noExiste"));
    }

    @Test
    void namedQueriesRequireLoadedFile() {
        assertThrows(NamedQueryException.class, () -> db.executeNamedQuery("listarUsuarios"));
        assertTrue(db.getNamedQueryNames().isEmpty());
    }

    // ================================================================= Transacciones

    @Test
    void explicitCommitPersistsChanges() {
        assertFalse(db.isTransactionActive());
        db.beginTransaction();
        assertTrue(db.isTransactionActive());
        insertUser(1, "Ana");
        insertUser(2, "Luis");
        db.commit();
        assertFalse(db.isTransactionActive());
        assertEquals(2, countUsers());

        // Tras desconectar y reconectar, los datos siguen ahí.
        db.disconnect();
        db.connect(validConfig());
        assertEquals(2, countUsers());
    }

    @Test
    void explicitRollbackDiscardsChanges() {
        insertUser(1, "Ana");
        db.beginTransaction();
        insertUser(2, "Luis");
        db.executeUpdate("DELETE FROM usuarios WHERE id = ?", 1);
        assertEquals(1, countUsers(), "dentro de la transacción se ven los cambios");
        db.rollback();
        assertFalse(db.isTransactionActive());
        assertEquals(1, countUsers());
        assertEquals("Ana", db.executeQuery("SELECT nombre FROM usuarios").getValue(0, 0));
    }

    @Test
    void callbackCommitsWhenEverythingSucceeds() {
        Integer total = db.executeInTransaction(ops -> {
            ops.executeUpdate("INSERT INTO usuarios (id, nombre) VALUES (?, ?)", 1, "Ana");
            ops.executeUpdate("INSERT INTO pedidos (id, usuario_id, total) VALUES (?, ?, ?)", 10, 1, 25.5);
            return ((Number) ops.executeQuery("SELECT COUNT(*) FROM pedidos").getValue(0, 0)).intValue();
        });
        assertEquals(1, total);
        assertFalse(db.isTransactionActive());
        assertEquals(1, countUsers());
    }

    @Test
    void callbackRollsBackWhenAnOperationFails() {
        insertUser(1, "Ana");
        QueryExecutionException e = assertThrows(QueryExecutionException.class, () -> db.executeInTransaction(ops -> {
            ops.executeUpdate("INSERT INTO usuarios (id, nombre) VALUES (?, ?)", 2, "Luis");
            ops.executeUpdate("INSERT INTO pedidos (id, usuario_id) VALUES (?, ?)", 10, 999); // FK inválida
            return null;
        }));
        assertTrue(e.getMessage().contains("Error al ejecutar"));
        assertFalse(db.isTransactionActive());
        assertEquals(1, countUsers(), "el INSERT de Luis se revirtió");
        // El componente sigue utilizable con normalidad.
        insertUser(3, "Eva");
        assertEquals(2, countUsers());
    }

    @Test
    void callbackRollsBackOnApplicationException() {
        assertThrows(IllegalStateException.class, () -> db.executeInTransaction(ops -> {
            ops.executeUpdate("INSERT INTO usuarios (id, nombre) VALUES (?, ?)", 1, "Ana");
            throw new IllegalStateException("regla de negocio incumplida");
        }));
        assertEquals(0, countUsers());
    }

    @Test
    void callbackReceivesOnlyQueryOperations() {
        db.executeInTransaction(ops -> {
            assertFalse(ops instanceof DBComponent, "el bloque no puede desconectar ni confirmar");
            return null;
        });
    }

    @Test
    void invalidTransactionStatesAreReported() {
        assertThrows(TransactionException.class, db::commit);
        assertThrows(TransactionException.class, db::rollback);
        db.beginTransaction();
        assertThrows(TransactionException.class, db::beginTransaction);
        assertThrows(TransactionException.class, () -> db.executeInTransaction(ops -> null));
        db.rollback();
    }

    @Test
    void disconnectRollsBackPendingTransaction() {
        db.beginTransaction();
        insertUser(1, "Ana");
        db.disconnect();
        db.connect(validConfig());
        assertEquals(0, countUsers(), "nunca se confirma trabajo de forma implícita");
        assertFalse(db.isTransactionActive());
    }

    @Test
    void transactionRequiresConnection() {
        db.disconnect();
        assertFalse(db.isTransactionActive());
        assertThrows(ConnectionException.class, db::beginTransaction);
        db.connect(validConfig());
    }

    /**
     * Tras un error dentro de una transacción explícita, PostgreSQL rechaza más sentencias hasta el
     * ROLLBACK, mientras que SQLite permite continuar. En ambos el ROLLBACK deja todo consistente.
     */
    @Test
    void rollbackAfterErrorInsideExplicitTransaction() {
        db.beginTransaction();
        insertUser(1, "Ana");
        assertThrows(QueryExecutionException.class, () -> insertUser(1, "Duplicado"));
        db.rollback();
        assertEquals(0, countUsers());
    }

    // ================================================================= Metadatos

    @Test
    void readsDatabaseInfo() {
        DatabaseInfo info = db.getDatabaseInfo();
        assertEquals(expectedProductName(), info.productName());
        assertFalse(info.productVersion().isBlank());
        assertFalse(info.driverName().isBlank());
        assertFalse(info.driverVersion().isBlank());
    }

    @Test
    void listsOnlyUserTables() {
        db.executeUpdate("CREATE TABLE contador (id INTEGER PRIMARY KEY)");
        try {
            assertEquals(List.of("contador", "pedidos", "usuarios"), db.listTables());
        } finally {
            db.executeUpdate("DROP TABLE contador");
        }
    }

    @Test
    void describesColumnsAndKeys() {
        TableMetadata pedidos = db.describeTable("pedidos");
        assertEquals("pedidos", pedidos.name());
        assertEquals(List.of("id", "usuario_id", "total"), pedidos.columns().stream().map(ColumnMetadata::name).toList());
        assertEquals(List.of("id"), pedidos.primaryKeyColumns());
        assertTrue(pedidos.isPrimaryKey("ID"));

        ColumnMetadata usuarioId = pedidos.columns().get(1);
        assertFalse(usuarioId.nullable());
        assertTrue(usuarioId.typeName().toLowerCase().startsWith("int"), usuarioId.typeName());
        assertTrue(pedidos.columns().get(2).nullable());

        assertEquals(1, pedidos.foreignKeys().size());
        ForeignKeyMetadata fk = pedidos.foreignKeys().get(0);
        assertEquals("usuario_id", fk.column());
        assertEquals("usuarios", fk.referencedTable());
        assertEquals("id", fk.referencedColumn());

        TableMetadata usuarios = db.describeTable("usuarios");
        assertTrue(usuarios.foreignKeys().isEmpty());
        ColumnMetadata nombre = usuarios.columns().get(1);
        assertTrue(nombre.typeName().toLowerCase().contains("varchar"), nombre.typeName());
        assertEquals(100, nombre.size());
    }

    @Test
    void tableNamesAreMatchedIgnoringCase() {
        assertEquals("usuarios", db.describeTable("USUARIOS").name());
    }

    @Test
    void underscoreInNameIsNotAWildcard() {
        db.executeUpdate("CREATE TABLE a_b (x INTEGER)");
        db.executeUpdate("CREATE TABLE axb (y INTEGER, z INTEGER)");
        try {
            assertEquals(List.of("x"), db.describeTable("a_b").columns().stream().map(ColumnMetadata::name).toList());
        } finally {
            db.executeUpdate("DROP TABLE a_b");
            db.executeUpdate("DROP TABLE axb");
        }
    }

    @Test
    void unknownTableFails() {
        MetadataException e = assertThrows(MetadataException.class, () -> db.describeTable("no_existe"));
        assertTrue(e.getMessage().contains("no existe"));
    }

    @Test
    void metadataRequiresConnection() {
        db.disconnect();
        assertThrows(ConnectionException.class, db::listTables);
        db.connect(validConfig());
    }
}
