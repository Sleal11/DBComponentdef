package com.dbcomponent.datamodel;

import com.dbcomponent.api.exception.DataModelException;
import com.dbcomponent.api.model.ColumnDefinition;
import com.dbcomponent.api.model.DataModel;
import com.dbcomponent.api.model.ForeignKeyDefinition;
import com.dbcomponent.api.model.TableDefinition;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Comprueba la coherencia interna de un {@link DataModel}. Acumula todos los errores encontrados.
 *
 * <p>Reglas:</p>
 * <ol>
 *   <li>El modelo tiene nombre y al menos una tabla.</li>
 *   <li>Cada tabla tiene nombre (único) y al menos una columna.</li>
 *   <li>Cada columna tiene nombre (único en su tabla) y tipo; la longitud, si existe, es positiva.</li>
 *   <li>Las columnas de la clave primaria existen en la tabla y no se repiten.</li>
 *   <li>Cada clave foránea indica columna local existente y una tabla y columna referenciadas que
 *       existen en el modelo.</li>
 * </ol>
 */
public final class DataModelValidator {

    /**
     * @param model  modelo a validar
     * @param source origen (para el mensaje de error)
     * @throws DataModelException con todos los errores si el modelo no es válido
     */
    public void validate(DataModel model, String source) {
        List<String> errors = new ArrayList<>();
        if (isBlank(model.name())) {
            errors.add("falta el nombre del modelo ('name')");
        }
        if (model.tables().isEmpty()) {
            errors.add("el modelo debe declarar al menos una tabla ('tables')");
        }
        Set<String> tableNames = new HashSet<>();
        for (int i = 0; i < model.tables().size(); i++) {
            TableDefinition table = model.tables().get(i);
            String where = isBlank(table.name()) ? "tabla #" + (i + 1) : "tabla '" + table.name() + "'";
            if (isBlank(table.name())) {
                errors.add(where + ": falta el nombre");
            } else if (!tableNames.add(table.name().toLowerCase())) {
                errors.add(where + ": el nombre está repetido");
            }
            validateColumns(table, where, errors);
            validatePrimaryKey(table, where, errors);
            validateForeignKeys(model, table, where, errors);
        }
        if (!errors.isEmpty()) {
            throw new DataModelException("Modelo inválido (" + source + ")", errors);
        }
    }

    private static void validateColumns(TableDefinition table, String where, List<String> errors) {
        if (table.columns().isEmpty()) {
            errors.add(where + ": debe tener al menos una columna");
        }
        Set<String> names = new HashSet<>();
        for (int i = 0; i < table.columns().size(); i++) {
            ColumnDefinition column = table.columns().get(i);
            String col = isBlank(column.name()) ? "columna #" + (i + 1) : "columna '" + column.name() + "'";
            if (isBlank(column.name())) {
                errors.add(where + ", " + col + ": falta el nombre");
            } else if (!names.add(column.name().toLowerCase())) {
                errors.add(where + ", " + col + ": el nombre está repetido");
            }
            if (isBlank(column.type())) {
                errors.add(where + ", " + col + ": falta el tipo ('type')");
            }
            if (column.length() != null && column.length() <= 0) {
                errors.add(where + ", " + col + ": la longitud debe ser positiva");
            }
        }
    }

    private static void validatePrimaryKey(TableDefinition table, String where, List<String> errors) {
        Set<String> seen = new HashSet<>();
        for (String column : table.primaryKey()) {
            if (isBlank(column)) {
                errors.add(where + ": la clave primaria contiene un nombre de columna vacío");
            } else if (table.findColumn(column).isEmpty()) {
                errors.add(where + ": la clave primaria usa la columna inexistente '" + column + "'");
            } else if (!seen.add(column)) {
                errors.add(where + ": la columna '" + column + "' está repetida en la clave primaria");
            }
        }
    }

    private static void validateForeignKeys(DataModel model, TableDefinition table, String where, List<String> errors) {
        for (ForeignKeyDefinition fk : table.foreignKeys()) {
            if (isBlank(fk.column())) {
                errors.add(where + ": una clave foránea no indica 'column'");
            } else if (table.findColumn(fk.column()).isEmpty()) {
                errors.add(where + ": la clave foránea usa la columna inexistente '" + fk.column() + "'");
            }
            if (isBlank(fk.referencedTable()) || isBlank(fk.referencedColumn())) {
                errors.add(where + ": la clave foránea '" + fk.column()
                        + "' debe indicar 'references' con 'table' y 'column'");
                continue;
            }
            Optional<TableDefinition> target = model.findTable(fk.referencedTable());
            if (target.isEmpty()) {
                errors.add(where + ": la clave foránea '" + fk.column() + "' referencia la tabla inexistente '"
                        + fk.referencedTable() + "'");
            } else if (target.get().findColumn(fk.referencedColumn()).isEmpty()) {
                errors.add(where + ": la clave foránea '" + fk.column() + "' referencia la columna inexistente '"
                        + fk.referencedTable() + "." + fk.referencedColumn() + "'");
            }
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
