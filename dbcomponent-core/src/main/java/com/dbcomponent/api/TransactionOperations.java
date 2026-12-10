package com.dbcomponent.api;

import com.dbcomponent.api.exception.TransactionException;

public interface TransactionOperations {

    void beginTransaction();

    void commit();

    void rollback();

    boolean isTransactionActive();

    <T> T executeInTransaction(TransactionCallback<T> callback);
}
