package com.dbcomponent.core;

import com.dbcomponent.adapter.AdapterRegistry;
import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.DatabaseDescriptor;
import com.dbcomponent.api.QueryResult;
import com.dbcomponent.api.TransactionCallback;
import com.dbcomponent.api.metadata.DatabaseInfo;
import com.dbcomponent.api.metadata.TableMetadata;
import com.dbcomponent.api.model.DataModel;
import com.dbcomponent.connection.ConnectionManager;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/**
 * Implementación de la fachada {@link DBComponent}. No contiene lógica JDBC propia: coordina y
 * delega en los servicios especializados de cada módulo.
 */
final class DefaultDBComponent implements DBComponent {

    private final ConnectionManager connectionManager;

    DefaultDBComponent(AdapterRegistry registry) {
        this.connectionManager = new ConnectionManager(registry);
    }

    // ------------------------------------------------------------------ Conexión

    @Override
    public List<DatabaseDescriptor> getSupportedDatabases() {
        return connectionManager.getRegistry().getDescriptors();
    }

    @Override
    public void connect(ConnectionConfig config) {
        connectionManager.connect(config);
    }

    @Override
    public void disconnect() {
        connectionManager.disconnect();
    }

    @Override
    public boolean isConnected() {
        return connectionManager.isConnected();
    }

    @Override
    public void close() {
        disconnect();
    }

    // ------------------------------------------------------------------ Consultas (etapa 7)

    @Override
    public QueryResult executeQuery(String sql, Object... params) {
        throw pending(7);
    }

    @Override
    public int executeUpdate(String sql, Object... params) {
        throw pending(7);
    }

    @Override
    public QueryResult execute(String sql, Object... params) {
        throw pending(7);
    }

    @Override
    public void loadNamedQueries(Path file) {
        throw pending(7);
    }

    @Override
    public void loadNamedQueries(InputStream in) {
        throw pending(7);
    }

    @Override
    public Set<String> getNamedQueryNames() {
        throw pending(7);
    }

    @Override
    public int getNamedQueryParameterCount(String name) {
        throw pending(7);
    }

    @Override
    public QueryResult executeNamedQuery(String name, Object... params) {
        throw pending(7);
    }

    @Override
    public int executeNamedUpdate(String name, Object... params) {
        throw pending(7);
    }

    @Override
    public QueryResult executeNamed(String name, Object... params) {
        throw pending(7);
    }

    // ------------------------------------------------------------------ Transacciones (etapa 8)

    @Override
    public void beginTransaction() {
        throw pending(8);
    }

    @Override
    public void commit() {
        throw pending(8);
    }

    @Override
    public void rollback() {
        throw pending(8);
    }

    @Override
    public boolean isTransactionActive() {
        throw pending(8);
    }

    @Override
    public <T> T executeInTransaction(TransactionCallback<T> callback) {
        throw pending(8);
    }

    // ------------------------------------------------------------------ Modelo de datos (etapa 9)

    @Override
    public DataModel loadDataModel(Path file) {
        throw pending(9);
    }

    @Override
    public DataModel loadDataModel(InputStream in) {
        throw pending(9);
    }

    // ------------------------------------------------------------------ Metadatos (etapa 10)

    @Override
    public DatabaseInfo getDatabaseInfo() {
        throw pending(10);
    }

    @Override
    public List<String> listTables() {
        throw pending(10);
    }

    @Override
    public TableMetadata describeTable(String table) {
        throw pending(10);
    }

    private static UnsupportedOperationException pending(int stage) {
        return new UnsupportedOperationException("Funcionalidad pendiente (etapa " + stage + ")");
    }
}
