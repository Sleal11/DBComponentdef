package com.dbcomponent.datamodel;

import java.util.List;

final class ModelDocument {

    public String name;
    public String version;
    public List<TableDocument> tables;

    static final class TableDocument {
        public String name;
        public List<ColumnDocument> columns;
        public List<String> primaryKey;
        public List<ForeignKeyDocument> foreignKeys;
    }

    static final class ColumnDocument {
        public String name;
        public String type;
        public Integer length;
        public Boolean nullable;
    }

    static final class ForeignKeyDocument {
        public String column;
        public ReferenceDocument references;
    }

    static final class ReferenceDocument {
        public String table;
        public String column;
    }
}
