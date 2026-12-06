package com.dbcomponent.metadata;

import com.dbcomponent.adapter.DatabaseAdapter;
import com.dbcomponent.api.exception.MetadataException;
import com.dbcomponent.api.metadata.ColumnMetadata;
import com.dbcomponent.api.metadata.DatabaseInfo;
import com.dbcomponent.api.metadata.ForeignKeyMetadata;
import com.dbcomponent.api.metadata.TableMetadata;
import com.dbcomponent.connection.ConnectionProvider;

import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Obtiene los metadatos de la base de datos conectada usando exclusivamente la API estándar
 * {@link DatabaseMetaData}.
 *
 * <p>Las diferencias entre gestores se resuelven por <b>polimorfismo</b> a través del adaptador
 * activo: {@link DatabaseAdapter#getMetadataSchema()} indica dónde buscar las tablas
 * ({@code public} en PostgreSQL, ninguno en SQLite) y {@link DatabaseAdapter#isSystemTable(String)}
 * descarta las tablas internas del gestor. Esta clase no contiene ningún {@code if} por gestor.</p>
 */
public final class MetadataReader {

    private static final String[] TABLE_TYPES = {"TABLE"};

    private final ConnectionProvider connectionProvider;

    /**
     * @param connectionProvider origen de la conexión activa
     */
    public MetadataReader(ConnectionProvider connectionProvider) {
        this.connectionProvider = Objects.requireNonNull(connectionProvider, "connectionProvider");
    }

    /**
     * @return información del gestor y del driver
     */
    public DatabaseInfo getDatabaseInfo() {
        try {
            DatabaseMetaData md = metaData();
            return new DatabaseInfo(md.getDatabaseProductName(), md.getDatabaseProductVersion(),
                    md.getDriverName(), md.getDriverVersion());
        } catch (SQLException e) {
            throw new MetadataException("No se pudo leer la información del gestor: " + e.getMessage(), e);
        }
    }

    /**
     * @return nombres de las tablas de usuario ordenados alfabéticamente
     */
    public List<String> listTables() {
        DatabaseAdapter adapter = connectionProvider.getActiveAdapter();
        try {
            DatabaseMetaData md = metaData();
            List<String> tables = new ArrayList<>();
            try (ResultSet rs = md.getTables(null, adapter.getMetadataSchema(), "%", TABLE_TYPES)) {
                while (rs.next()) {
                    String name = rs.getString("TABLE_NAME");
                    if (!adapter.isSystemTable(name)) {
                        tables.add(name);
                    }
                }
            }
            tables.sort(String.CASE_INSENSITIVE_ORDER);
            return List.copyOf(tables);
        } catch (SQLException e) {
            throw new MetadataException("No se pudo obtener la lista de tablas: " + e.getMessage(), e);
        }
    }

    /**
     * @param table nombre de la tabla
     * @return columnas, clave primaria y claves foráneas
     * @throws MetadataException si la tabla no existe
     */
    public TableMetadata describeTable(String table) {
        String name = resolveTableName(table);
        String schema = connectionProvider.getActiveAdapter().getMetadataSchema();
        try {
            DatabaseMetaData md = metaData();
            return new TableMetadata(name, readColumns(md, schema, name), readPrimaryKey(md, schema, name),
                    readForeignKeys(md, schema, name));
        } catch (SQLException e) {
            throw new MetadataException("No se pudo describir la tabla '" + name + "': " + e.getMessage(), e);
        }
    }

    /**
     * Busca el nombre real de la tabla: coincidencia exacta o, si no, una única coincidencia sin
     * distinguir mayúsculas/minúsculas (PostgreSQL guarda los nombres en minúsculas).
     */
    private String resolveTableName(String table) {
        if (table == null || table.isBlank()) {
            throw new MetadataException("Debe indicar el nombre de la tabla.");
        }
        String wanted = table.trim();
        List<String> tables = listTables();
        if (tables.contains(wanted)) {
            return wanted;
        }
        List<String> matches = tables.stream().filter(t -> t.equalsIgnoreCase(wanted)).toList();
        if (matches.size() == 1) {
            return matches.get(0);
        }
        throw new MetadataException("La tabla '" + wanted + "' no existe. Tablas disponibles: " + tables);
    }

    private static List<ColumnMetadata> readColumns(DatabaseMetaData md, String schema, String table)
            throws SQLException {
        // TreeMap por ORDINAL_POSITION: garantiza el orden de definición.
        TreeMap<Integer, ColumnMetadata> columns = new TreeMap<>();
        try (ResultSet rs = md.getColumns(null, schema, escape(md, table), "%")) {
            while (rs.next()) {
                if (!table.equals(rs.getString("TABLE_NAME"))) {
                    continue;   // '_' es comodín en los patrones de metadatos
                }
                columns.put(rs.getInt("ORDINAL_POSITION"), new ColumnMetadata(
                        rs.getString("COLUMN_NAME"),
                        rs.getString("TYPE_NAME"),
                        rs.getInt("COLUMN_SIZE"),
                        rs.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls));
            }
        }
        return new ArrayList<>(columns.values());
    }

    private static List<String> readPrimaryKey(DatabaseMetaData md, String schema, String table) throws SQLException {
        TreeMap<Integer, String> keyColumns = new TreeMap<>();
        try (ResultSet rs = md.getPrimaryKeys(null, schema, table)) {
            while (rs.next()) {
                keyColumns.put(rs.getInt("KEY_SEQ"), rs.getString("COLUMN_NAME"));
            }
        }
        return new ArrayList<>(keyColumns.values());
    }

    private static List<ForeignKeyMetadata> readForeignKeys(DatabaseMetaData md, String schema, String table)
            throws SQLException {
        List<ForeignKeyMetadata> keys = new ArrayList<>();
        try (ResultSet rs = md.getImportedKeys(null, schema, table)) {
            while (rs.next()) {
                String fkName = rs.getString("FK_NAME");
                keys.add(new ForeignKeyMetadata(fkName == null ? "" : fkName,
                        rs.getString("FKCOLUMN_NAME"),
                        rs.getString("PKTABLE_NAME"),
                        rs.getString("PKCOLUMN_NAME")));
            }
        }
        return keys;
    }

    private static String escape(DatabaseMetaData md, String name) throws SQLException {
        String escape = md.getSearchStringEscape();
        if (escape == null || escape.isEmpty()) {
            return name;
        }
        return name.replace(escape, escape + escape).replace("_", escape + "_").replace("%", escape + "%");
    }

    private DatabaseMetaData metaData() throws SQLException {
        return connectionProvider.getConnection().getMetaData();
    }
}
