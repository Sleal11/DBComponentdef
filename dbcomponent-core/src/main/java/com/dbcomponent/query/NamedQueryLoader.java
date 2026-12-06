package com.dbcomponent.query;

import com.dbcomponent.api.exception.NamedQueryException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Lee y valida un archivo de consultas nombradas ({@code Queries.json}).
 *
 * <p>Formato (el del enunciado): un objeto JSON cuyas claves son los nombres y cuyos valores son
 * las sentencias SQL, con parámetros posicionales {@code ?}.</p>
 * <pre>{@code
 * {
 *   "listarUsuarios": "SELECT * FROM usuarios",
 *   "buscarUsuario":  "SELECT * FROM usuarios WHERE id = ?"
 * }
 * }</pre>
 *
 * <p>Esta clase solo sabe de JSON; no conoce la base de datos ni ejecuta nada.</p>
 */
public final class NamedQueryLoader {

    private final ObjectMapper mapper = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);

    /**
     * @param file archivo JSON
     * @return consultas por nombre, en el orden del archivo
     * @throws NamedQueryException si el archivo no existe o no es válido
     */
    public Map<String, String> load(Path file) {
        Objects.requireNonNull(file, "file");
        try (InputStream in = Files.newInputStream(file)) {
            return load(in, file.toString());
        } catch (NoSuchFileException e) {
            throw new NamedQueryException("No existe el archivo de consultas: " + file, e);
        } catch (IOException e) {
            throw new NamedQueryException("No se pudo leer el archivo de consultas " + file + ": " + e.getMessage(), e);
        }
    }

    /**
     * @param in flujo con el JSON (no se cierra)
     * @return consultas por nombre, en el orden del archivo
     * @throws NamedQueryException si el contenido no es válido
     */
    public Map<String, String> load(InputStream in) {
        Objects.requireNonNull(in, "in");
        return load(in, "flujo de entrada");
    }

    private Map<String, String> load(InputStream in, String source) {
        JsonNode root;
        try {
            root = mapper.readTree(new NonClosingInputStream(in));
        } catch (JsonProcessingException e) {
            throw new NamedQueryException("JSON mal formado en " + source + ": " + e.getOriginalMessage(), e);
        } catch (IOException e) {
            throw new NamedQueryException("No se pudo leer " + source + ": " + e.getMessage(), e);
        }
        return validate(root, source);
    }

    private static Map<String, String> validate(JsonNode root, String source) {
        if (root == null || root.isMissingNode() || !root.isObject()) {
            throw new NamedQueryException("El contenido de " + source
                    + " debe ser un objeto JSON {\"nombre\": \"SQL\", ...}.");
        }
        Map<String, String> queries = new LinkedHashMap<>();
        List<String> errors = new ArrayList<>();
        Iterator<Map.Entry<String, JsonNode>> fields = root.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String name = field.getKey().trim();
            JsonNode value = field.getValue();
            if (name.isEmpty()) {
                errors.add("hay una consulta con nombre vacío");
            } else if (!value.isTextual()) {
                errors.add("la consulta '" + name + "' debe ser un texto SQL");
            } else if (value.asText().isBlank()) {
                errors.add("la consulta '" + name + "' está vacía");
            } else {
                queries.put(name, value.asText().trim());
            }
        }
        if (!errors.isEmpty()) {
            throw new NamedQueryException("Archivo de consultas inválido (" + source + "): " + String.join("; ", errors));
        }
        return queries;
    }

    /** Evita que Jackson cierre el flujo de la aplicación. */
    private static final class NonClosingInputStream extends java.io.FilterInputStream {
        NonClosingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public void close() {
            // el flujo pertenece a quien lo pasó
        }
    }
}
