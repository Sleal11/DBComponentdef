package com.dbcomponent.api;

@FunctionalInterface
public interface TransactionCallback<T> {

    T doInTransaction(QueryOperations ops);
}
