package com.dbcomponent.api;

import com.dbcomponent.api.exception.ConnectionException;

import java.util.List;

public interface ConnectionOperations {

    List<DatabaseDescriptor> getSupportedDatabases();

    void connect(ConnectionConfig config);

    void disconnect();

    boolean isConnected();
}
