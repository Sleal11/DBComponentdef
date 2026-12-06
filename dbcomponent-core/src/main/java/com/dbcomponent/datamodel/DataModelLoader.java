package com.dbcomponent.datamodel;

import com.dbcomponent.api.exception.DataModelException;
import com.dbcomponent.api.model.ColumnDefinition;
import com.dbcomponent.api.model.DataModel;
import com.dbcomponent.api.model.ForeignKeyDefinition;
import com.dbcomponent.api.model.TableDefinition;
import com.fasterxml.jackson.core.JsonLocation;
import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.exc.UnrecognizedPropertyException;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Lee un archivo {@code Model.yml}, lo interpreta y lo valida.
 *
 * <p>Formato del archivo (documentado también en {@code docs/02-implementacion.md}):</p>
 * <pre>
 * name: tienda               # obligatorio
 * version: "1.0"             # opcional
 * tables:                    # al menos una
 *   - name: usuarios
 *     columns:               # al menos una
 *       - name: id
 *         type: INTEGER
 *         nullable: false    # opcional, por defecto true
 *       - name: nombre
 *         type: VARCHAR
 *         length: 100        # opcional
 *     primaryKey: [id]       # opcional; lista (admite clave compuesta)
 *     foreignKeys:           # opcional
 *       - column: usuario_id
 *         references: { table: usuarios, column: id }
 * </pre>
 */
public final class DataModelLoader {

    private final ObjectMapper mapper = new ObjectMapper(new YAMLFactory())
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY);
    private final DataModelValidator validator = new DataModelValidator();

    /**
     * @param file ruta del YAML
     * @return modelo validado
     * @throws DataModelException si el archivo no existe, no es válido o el modelo es incoherente
     */
    public DataModel load(Path file) {
        Objects.requireNonNull(file, "file");
        try (InputStream in = Files.newInputStream(file)) {
            return load(in, file.toString());
        } catch (NoSuchFileException e) {
            throw new DataModelException("No existe el archivo del modelo: " + file, e);
        } catch (IOException e) {
            throw new DataModelException("No se pudo leer el archivo del modelo " + file + ": " + e.getMessage(), e);
        }
    }

    /**
     * @param in flujo con el YAML (no se cierra)
     * @return modelo validado
     * @throws DataModelException si el contenido no es válido o el modelo es incoherente
     */
    public DataModel load(InputStream in) {
        Objects.requireNonNull(in, "in");
        return load(in, "flujo de entrada");
    }

    private DataModel load(InputStream in, String source) {
        ModelDocument document = read(in, source);
        DataModel model = interpret(document);
        validator.validate(model, source);
        return model;
    }

    // ------------------------------------------------------------------ 1. Lectura

    private ModelDocument read(InputStream in, String source) {
        try (JsonParser parser = mapper.getFactory().createParser(new NonClosingInputStream(in))) {
            if (parser.nextToken() == null) {
                throw new DataModelException("Modelo inválido (" + source + ")", List.of("el archivo está vacío"));
            }
            ModelDocument document = mapper.readValue(parser, ModelDocument.class);
            if (document == null) {
                throw new DataModelException("Modelo inválido (" + source + ")", List.of("el archivo está vacío"));
            }
            return document;
        } catch (JsonProcessingException e) {
            throw translate(e, source);
        } catch (IOException e) {
            throw new DataModelException("No se pudo leer " + source + ": " + e.getMessage(), e);
        }
    }

    /** Convierte los errores de Jackson en mensajes comprensibles. */
    private static DataModelException translate(JsonProcessingException e, String source) {
        JsonParseException syntaxError = findSyntaxError(e);
        if (syntaxError != null) {
            return new DataModelException("YAML mal formado en " + source + location(syntaxError.getLocation()) + ": "
                    + syntaxError.getOriginalMessage(), e);
        }
        if (e instanceof UnrecognizedPropertyException unknown) {
            return new DataModelException("Modelo inválido (" + source + ")", List.of("propiedad desconocida '"
                    + unknown.getPropertyName() + "' en " + path(unknown) + location(unknown.getLocation())
                    + ". Propiedades válidas: " + unknown.getKnownPropertyIds()));
        }
        if (e instanceof JsonMappingException mapping) {
            return new DataModelException("Modelo inválido (" + source + ")", List.of("valor con formato incorrecto en "
                    + path(mapping) + location(mapping.getLocation()) + ": " + mapping.getOriginalMessage()));
        }
        return new DataModelException("No se pudo interpretar " + source + ": " + e.getOriginalMessage(), e);
    }

    private static JsonParseException findSyntaxError(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof JsonParseException parse) {
                return parse;
            }
        }
        return null;
    }

    private static String path(JsonMappingException e) {
        String path = e.getPath().stream()
                .map(ref -> ref.getFieldName() != null ? ref.getFieldName() : "[" + ref.getIndex() + "]")
                .collect(Collectors.joining(".")).replace(".[", "[");
        return path.isEmpty() ? "la raíz" : "'" + path + "'";
    }

    private static String location(JsonLocation location) {
        return location == null || location.getLineNr() < 0 ? "" : " (línea " + location.getLineNr() + ")";
    }

    // ------------------------------------------------------------------ 2. Interpretación

    private static DataModel interpret(ModelDocument document) {
        List<TableDefinition> tables = new ArrayList<>();
        for (ModelDocument.TableDocument table : nonNull(document.tables)) {
            if (table == null) {
                tables.add(new TableDefinition(null, null, null, null));
                continue;
            }
            List<ColumnDefinition> columns = new ArrayList<>();
            for (ModelDocument.ColumnDocument column : nonNull(table.columns)) {
                columns.add(column == null ? new ColumnDefinition(null, null, null, true)
                        : new ColumnDefinition(trim(column.name), trim(column.type), column.length,
                        column.nullable == null || column.nullable));
            }
            List<ForeignKeyDefinition> foreignKeys = new ArrayList<>();
            for (ModelDocument.ForeignKeyDocument fk : nonNull(table.foreignKeys)) {
                ModelDocument.ReferenceDocument ref = fk == null ? null : fk.references;
                foreignKeys.add(new ForeignKeyDefinition(fk == null ? null : trim(fk.column),
                        ref == null ? null : trim(ref.table), ref == null ? null : trim(ref.column)));
            }
            List<String> primaryKey = nonNull(table.primaryKey).stream().map(DataModelLoader::trim).toList();
            tables.add(new TableDefinition(trim(table.name), columns, primaryKey, foreignKeys));
        }
        return new DataModel(trim(document.name), trim(document.version), tables);
    }

    private static <T> List<T> nonNull(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    /** Evita que Jackson cierre el flujo de la aplicación. */
    private static final class NonClosingInputStream extends FilterInputStream {
        NonClosingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public void close() {
            // el flujo pertenece a quien lo pasó
        }
    }
}
