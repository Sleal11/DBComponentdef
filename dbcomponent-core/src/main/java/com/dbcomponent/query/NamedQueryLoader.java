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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class NamedQueryLoader {

    private final ObjectMapper mapper = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);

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
        for (Map.Entry<String, JsonNode> field : root.properties()) {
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

    private static final class NonClosingInputStream extends java.io.FilterInputStream {
        NonClosingInputStream(InputStream in) {
            super(in);
        }

        @Override
        public void close() {
        }
    }
}
