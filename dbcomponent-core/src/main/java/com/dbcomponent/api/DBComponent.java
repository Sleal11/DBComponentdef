package com.dbcomponent.api;

public interface DBComponent extends ConnectionOperations, QueryOperations, TransactionOperations,
        MetadataOperations, DataModelOperations, AutoCloseable {

    @Override
    void close();
}
