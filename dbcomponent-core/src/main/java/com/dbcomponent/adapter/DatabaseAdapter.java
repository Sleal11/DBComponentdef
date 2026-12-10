package com.dbcomponent.adapter;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.DatabaseDescriptor;

import java.sql.Connection;
import java.sql.SQLException;

public interface DatabaseAdapter {

    DatabaseDescriptor getDescriptor();

    Connection openConnection(ConnectionConfig config) throws SQLException;

    String getMetadataSchema();

    boolean isSystemTable(String tableName);
}
