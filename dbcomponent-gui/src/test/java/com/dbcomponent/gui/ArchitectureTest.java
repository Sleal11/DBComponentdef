package com.dbcomponent.gui;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifica automáticamente que la GUI está desacoplada del componente: solo puede usar su contrato
 * público ({@code com.dbcomponent.api.*}) y la fábrica (únicamente desde {@code DemoApplication}),
 * y nunca JDBC directamente. Analiza los {@code import} y también los nombres completamente
 * calificados escritos en el código sin import.
 */
class ArchitectureTest {


    @Test
    void guiUsesOnlyThePublicContractOfTheComponent() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                for (String type : referencedTypes(Files.readString(file))) {
                    if (!isAllowed(type, file)) {
                        violations.add(file.getFileName() + " usa " + type);
                    }
                }
            }
        }
        assertTrue(violations.isEmpty(), "Dependencias no permitidas:\n" + String.join("\n", violations));
    }

    private static boolean isAllowed(String imported, Path file) {
        if (imported.startsWith("java.sql") || imported.startsWith("javax.sql")) {
            return false;   // la GUI no usa JDBC
        }
        if (!imported.startsWith("com.dbcomponent.")) {
            return true;
        }
        if (imported.startsWith("com.dbcomponent.api.") || imported.startsWith("com.dbcomponent.gui.")) {
            return true;
        }
        return imported.equals("com.dbcomponent.core.DBComponentFactory")
                && file.getFileName().toString().equals("DemoApplication.java");
    }

    /** Nombres calificados (p. ej. {@code javax.swing.JFrame}) usados en el código, con o sin import. */
    private static final Pattern QUALIFIED_NAME = Pattern.compile("\\b((?:[a-z_][a-z0-9_]*\\.)+[A-Z][A-Za-z0-9_]*)");

    /**
     * Devuelve todas las referencias a tipos de un archivo: los {@code import} y los nombres
     * completamente calificados escritos en el código. Se ignoran comentarios y textos entre
     * comillas, que no son dependencias reales.
     */
    private static List<String> referencedTypes(String source) {
        List<String> found = new ArrayList<>();
        Matcher m = QUALIFIED_NAME.matcher(codeOnly(source));
        while (m.find()) {
            found.add(m.group(1));
        }
        return found;
    }

    /** Sustituye comentarios, textos y caracteres literales por espacios. */
    static String codeOnly(String source) {
        StringBuilder out = new StringBuilder(source.length());
        int i = 0;
        int n = source.length();
        while (i < n) {
            if (source.startsWith("//", i)) {
                int end = source.indexOf('\n', i);
                i = end < 0 ? n : end;
            } else if (source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
            } else if (source.startsWith("\"\"\"", i)) {
                int end = source.indexOf("\"\"\"", i + 3);
                i = end < 0 ? n : end + 3;
            } else if (source.charAt(i) == '"' || source.charAt(i) == '\'') {
                char quote = source.charAt(i);
                i++;
                while (i < n && source.charAt(i) != quote) {
                    i += source.charAt(i) == '\\' ? 2 : 1;
                }
                i++;
            } else {
                out.append(source.charAt(i));
                i++;
                continue;
            }
            out.append(' ');
        }
        return out.toString();
    }
}
