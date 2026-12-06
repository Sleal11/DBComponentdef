package com.dbcomponent.connection;

import com.dbcomponent.adapter.DatabaseAdapter;

import java.sql.Connection;

/**
 * Acceso a la conexión activa para los servicios internos ({@code QueryExecutor},
 * {@code TransactionManager}, {@code MetadataReader}).
 *
 * <p>Los servicios dependen de esta interfaz y no de la clase {@link ConnectionManager}
 * (inversión de dependencias): así todos comparten la misma conexión sin conocer cómo se abre.</p>
 */
public interface ConnectionProvider {

    /**
     * @return la conexión activa (nunca {@code null})
     * @throws com.dbcomponent.api.exception.ConnectionException si no hay conexión activa
     */
    Connection getConnection();

    /**
     * @return el adaptador del gestor conectado
     * @throws com.dbcomponent.api.exception.ConnectionException si no hay conexión activa
     */
    DatabaseAdapter getActiveAdapter();

    /**
     * @return {@code true} si hay una conexión abierta
     */
    boolean isConnected();
}
