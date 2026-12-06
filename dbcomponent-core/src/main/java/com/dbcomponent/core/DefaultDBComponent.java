package com.dbcomponent.core;

import com.dbcomponent.adapter.AdapterRegistry;
import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.DatabaseDescriptor;
import com.dbcomponent.api.QueryOperations;
import com.dbcomponent.api.QueryResult;
import com.dbcomponent.api.TransactionCallback;
import com.dbcomponent.api.metadata.DatabaseInfo;
import com.dbcomponent.api.metadata.TableMetadata;
import com.dbcomponent.api.model.DataModel;
import com.dbcomponent.connection.ConnectionManager;
import com.dbcomponent.datamodel.DataModelLoader;
import com.dbcomponent.metadata.MetadataReader;
import com.dbcomponent.query.NamedQueryLoader;
import com.dbcomponent.query.NamedQueryRegistry;
import com.dbcomponent.query.QueryExecutor;
import com.dbcomponent.transaction.TransactionManager;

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
    private final QueryExecutor queryExecutor;
    private final NamedQueryLoader namedQueryLoader = new NamedQueryLoader();
    private final NamedQueryRegistry namedQueries = new NamedQueryRegistry();
    private final TransactionManager transactionManager;
    private final DataModelLoader dataModelLoader = new DataModelLoader();
    private final MetadataReader metadataReader;
    /** Vista restringida que reciben los bloques transaccionales: solo operaciones de consulta. */
    private final QueryOperations transactionalView = new QueryOperationsView(this);

    DefaultDBComponent(AdapterRegistry registry) {
        this.connectionManager = new ConnectionManager(registry);
        this.queryExecutor = new QueryExecutor(connectionManager);
        this.transactionManager = new TransactionManager(connectionManager);
        this.metadataReader = new MetadataReader(connectionManager);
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

    // ------------------------------------------------------------------ Consultas

    @Override
    public QueryResult executeQuery(String sql, Object... params) {
        return queryExecutor.executeQuery(sql, params);
    }

    @Override
    public int executeUpdate(String sql, Object... params) {
        return queryExecutor.executeUpdate(sql, params);
    }

    @Override
    public QueryResult execute(String sql, Object... params) {
        return queryExecutor.execute(sql, params);
    }

    // ------------------------------------------------------------------ Consultas nombradas

    @Override
    public void loadNamedQueries(Path file) {
        namedQueries.replaceAll(namedQueryLoader.load(file));
    }

    @Override
    public void loadNamedQueries(InputStream in) {
        namedQueries.replaceAll(namedQueryLoader.load(in));
    }

    @Override
    public Set<String> getNamedQueryNames() {
        return namedQueries.getNames();
    }

    @Override
    public int getNamedQueryParameterCount(String name) {
        return namedQueries.getParameterCount(name);
    }

    @Override
    public QueryResult executeNamedQuery(String name, Object... params) {
        return queryExecutor.executeQuery(namedQueries.getSql(name), params);
    }

    @Override
    public int executeNamedUpdate(String name, Object... params) {
        return queryExecutor.executeUpdate(namedQueries.getSql(name), params);
    }

    @Override
    public QueryResult executeNamed(String name, Object... params) {
        return queryExecutor.execute(namedQueries.getSql(name), params);
    }

    // ------------------------------------------------------------------ Transacciones

    @Override
    public void beginTransaction() {
        transactionManager.begin();
    }

    @Override
    public void commit() {
        transactionManager.commit();
    }

    @Override
    public void rollback() {
        transactionManager.rollback();
    }

    @Override
    public boolean isTransactionActive() {
        return transactionManager.isActive();
    }

    @Override
    public <T> T executeInTransaction(TransactionCallback<T> callback) {
        return transactionManager.execute(callback, transactionalView);
    }

    // ------------------------------------------------------------------ Modelo de datos

    @Override
    public DataModel loadDataModel(Path file) {
        return dataModelLoader.load(file);
    }

    @Override
    public DataModel loadDataModel(InputStream in) {
        return dataModelLoader.load(in);
    }

    // ------------------------------------------------------------------ Metadatos

    @Override
    public DatabaseInfo getDatabaseInfo() {
        return metadataReader.getDatabaseInfo();
    }

    @Override
    public List<String> listTables() {
        return metadataReader.listTables();
    }

    @Override
    public TableMetadata describeTable(String table) {
        return metadataReader.describeTable(table);
    }
}
