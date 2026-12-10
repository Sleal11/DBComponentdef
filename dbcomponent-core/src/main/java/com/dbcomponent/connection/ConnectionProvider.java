package com.dbcomponent.connection;

import com.dbcomponent.adapter.DatabaseAdapter;

import java.sql.Connection;

public interface ConnectionProvider {

    Connection getConnection();

    DatabaseAdapter getActiveAdapter();

    boolean isConnected();
}
