package com.dbcomponent.datamodel;

import java.util.List;

/**
 * Estructura literal del archivo {@code Model.yml}, tal como la lee Jackson. Es interna: la
 * aplicación nunca la ve (recibe {@code com.dbcomponent.api.model.DataModel}).
 *
 * <p>Las propiedades desconocidas del YAML provocan un error, para detectar erratas como
 * {@code nulable}.</p>
 */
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
