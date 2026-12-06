package com.dbcomponent.api;

/**
 * Fachada del componente de acceso a bases de datos.
 *
 * <p>Reúne, por <b>herencia de interfaces</b>, las cinco capacidades del componente. Una aplicación
 * puede trabajar con esta interfaz completa o pasar a cada parte de su código solo la
 * sub-interfaz que necesita (por ejemplo, un panel de metadatos solo recibe
 * {@link MetadataOperations}).</p>
 *
 * <p>Las instancias se obtienen con {@code com.dbcomponent.core.DBComponentFactory}. Implementa
 * {@link AutoCloseable}, de modo que puede usarse en un {@code try-with-resources}:</p>
 *
 * <pre>{@code
 * try (DBComponent db = DBComponentFactory.create()) {
 *     db.connect(ConnectionConfig.builder("sqlite").database("demo.db").build());
 *     QueryResult r = db.executeQuery("SELECT * FROM usuarios WHERE id = ?", 1);
 * }
 * }</pre>
 *
 * <p>Una instancia no está pensada para usarse desde varios hilos a la vez: una conexión JDBC solo
 * admite una operación simultánea.</p>
 */
public interface DBComponent extends ConnectionOperations, QueryOperations, TransactionOperations,
        MetadataOperations, DataModelOperations, AutoCloseable {

    /**
     * Equivale a {@link #disconnect()}. Se redefine sin {@code throws Exception}.
     */
    @Override
    void close();
}
