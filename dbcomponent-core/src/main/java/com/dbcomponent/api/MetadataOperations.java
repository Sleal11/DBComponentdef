package com.dbcomponent.api;

import com.dbcomponent.api.exception.MetadataException;
import com.dbcomponent.api.metadata.DatabaseInfo;
import com.dbcomponent.api.metadata.TableMetadata;

import java.util.List;

public interface MetadataOperations {

    DatabaseInfo getDatabaseInfo();

    List<String> listTables();

    TableMetadata describeTable(String table);
}
