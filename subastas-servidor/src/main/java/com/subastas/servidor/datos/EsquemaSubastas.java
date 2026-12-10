package com.subastas.servidor.datos;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.api.metadata.ColumnMetadata;
import com.dbcomponent.api.metadata.ForeignKeyMetadata;
import com.dbcomponent.api.metadata.TableMetadata;
import com.dbcomponent.api.model.ColumnDefinition;
import com.dbcomponent.api.model.DataModel;
import com.dbcomponent.api.model.ForeignKeyDefinition;
import com.dbcomponent.api.model.TableDefinition;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Prepara la base de datos del servidor usando cuatro funciones de DBComponent:
 * <ol>
 *   <li>carga las sentencias de {@code Queries.json} (Named Queries);</li>
 *   <li>crea las tablas si no existen;</li>
 *   <li>carga {@code Model.yml} (modelo de datos);</li>
 *   <li>compara el modelo con las tablas reales leídas con los metadatos ({@code describeTable}).</li>
 * </ol>
 */
public final class EsquemaSubastas {

    private static final String QUERIES = "Queries.json";
    private static final String MODELO = "Model.yml";

    private EsquemaSubastas() {
    }

    /**
     * Deja la base lista para usar.
     *
     * @param db componente ya conectado
     * @return el modelo de datos cargado
     * @throws IllegalStateException si las tablas reales no coinciden con {@code Model.yml}
     */
    public static DataModel preparar(DBComponent db) {
        try (InputStream in = recurso(QUERIES)) {
            db.loadNamedQueries(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        db.executeNamedUpdate("crearTablaUsuarios");
        db.executeNamedUpdate("crearTablaSubastas");
        db.executeNamedUpdate("crearTablaPujas");
        db.executeNamedUpdate("crearIndicePujas");

        DataModel modelo = cargarModelo(db);
        List<String> diferencias = verificar(db, modelo);
        if (!diferencias.isEmpty()) {
            throw new IllegalStateException("Las tablas de la base de datos no coinciden con Model.yml: "
                    + String.join("; ", diferencias));
        }
        return modelo;
    }

    /**
     * @param db componente
     * @return el modelo de {@code Model.yml}, validado por DBComponent
     */
    public static DataModel cargarModelo(DBComponent db) {
        try (InputStream in = recurso(MODELO)) {
            return db.loadDataModel(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Compara el modelo con las tablas reales: existencia de cada columna, columnas que admiten nulos,
     * clave primaria y claves foráneas.
     *
     * @param db     componente conectado
     * @param modelo modelo esperado
     * @return lista de diferencias (vacía si todo coincide)
     */
    public static List<String> verificar(DBComponent db, DataModel modelo) {
        List<String> diferencias = new ArrayList<>();
        List<String> existentes = db.listTables().stream().map(t -> t.toLowerCase(Locale.ROOT)).toList();
        for (TableDefinition tabla : modelo.tables()) {
            if (!existentes.contains(tabla.name().toLowerCase(Locale.ROOT))) {
                diferencias.add("falta la tabla " + tabla.name());
                continue;
            }
            TableMetadata real = db.describeTable(tabla.name());
            for (ColumnDefinition col : tabla.columns()) {
                Optional<ColumnMetadata> encontrada = real.columns().stream()
                        .filter(c -> c.name().equalsIgnoreCase(col.name())).findFirst();
                if (encontrada.isEmpty()) {
                    diferencias.add(tabla.name() + ": falta la columna " + col.name());
                } else if (!tabla.primaryKey().contains(col.name()) && encontrada.get().nullable() != col.nullable()) {
                    // (SQLite informa las claves primarias no enteras como anulables; por eso se excluyen.)
                    diferencias.add(tabla.name() + "." + col.name() + ": "
                            + (col.nullable() ? "debería admitir" : "no debería admitir") + " nulos");
                }
            }
            List<String> pkReal = real.primaryKeyColumns().stream().map(c -> c.toLowerCase(Locale.ROOT)).toList();
            List<String> pkModelo = tabla.primaryKey().stream().map(c -> c.toLowerCase(Locale.ROOT)).toList();
            if (!pkReal.equals(pkModelo)) {
                diferencias.add(tabla.name() + ": clave primaria " + pkReal + " en lugar de " + pkModelo);
            }
            for (ForeignKeyDefinition fk : tabla.foreignKeys()) {
                boolean existe = real.foreignKeys().stream().anyMatch(r -> coincide(r, fk));
                if (!existe) {
                    diferencias.add(tabla.name() + ": falta la clave foránea " + fk.column() + " → "
                            + fk.referencedTable() + "." + fk.referencedColumn());
                }
            }
        }
        return diferencias;
    }

    private static boolean coincide(ForeignKeyMetadata real, ForeignKeyDefinition esperada) {
        return real.column().equalsIgnoreCase(esperada.column())
                && real.referencedTable().equalsIgnoreCase(esperada.referencedTable())
                && real.referencedColumn().equalsIgnoreCase(esperada.referencedColumn());
    }

    private static InputStream recurso(String nombre) {
        InputStream in = EsquemaSubastas.class.getResourceAsStream(nombre);
        if (in == null) {
            throw new IllegalStateException("No se encontró el recurso " + nombre);
        }
        return in;
    }
}
