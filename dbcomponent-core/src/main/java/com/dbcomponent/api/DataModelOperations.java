package com.dbcomponent.api;

import com.dbcomponent.api.exception.DataModelException;
import com.dbcomponent.api.model.DataModel;

import java.io.InputStream;
import java.nio.file.Path;

public interface DataModelOperations {

    DataModel loadDataModel(Path file);

    DataModel loadDataModel(InputStream in);
}
