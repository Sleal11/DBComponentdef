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
 * y nunca JDBC directamente.
 */
class ArchitectureTest {

    private static final Pattern IMPORT = Pattern.compile("^import\\s+(?:static\\s+)?([\\w.]+)", Pattern.MULTILINE);

    @Test
    void guiUsesOnlyThePublicContractOfTheComponent() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file);
                Matcher m = IMPORT.matcher(source);
                while (m.find()) {
                    String imported = m.group(1);
                    if (!isAllowed(imported, file)) {
                        violations.add(file.getFileName() + " importa " + imported);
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
}
