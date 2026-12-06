package com.dbcomponent.gui.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Divide un guion SQL en sentencias separadas por {@code ;}, sin cortar dentro de textos entre
 * comillas ni comentarios. Descarta los fragmentos que solo contienen comentarios.
 */
public final class SqlScriptSplitter {

    private SqlScriptSplitter() {
    }

    /**
     * @param script texto con una o varias sentencias
     * @return sentencias, sin el {@code ;} final
     */
    public static List<String> split(String script) {
        List<String> statements = new ArrayList<>();
        if (script == null) {
            return statements;
        }
        StringBuilder current = new StringBuilder();
        StringBuilder meaningful = new StringBuilder();   // contenido sin comentarios
        int i = 0;
        int n = script.length();
        while (i < n) {
            char c = script.charAt(i);
            if (c == '\'' || c == '"') {
                int end = script.indexOf(c, i + 1);
                end = end < 0 ? n : end + 1;
                current.append(script, i, end);
                meaningful.append(script, i, end);
                i = end;
            } else if (c == '-' && i + 1 < n && script.charAt(i + 1) == '-') {
                int end = script.indexOf('\n', i);
                end = end < 0 ? n : end;
                current.append(script, i, end);
                i = end;
            } else if (c == '/' && i + 1 < n && script.charAt(i + 1) == '*') {
                int end = script.indexOf("*/", i + 2);
                end = end < 0 ? n : end + 2;
                current.append(script, i, end);
                i = end;
            } else if (c == ';') {
                add(statements, current, meaningful);
                i++;
            } else {
                current.append(c);
                meaningful.append(c);
                i++;
            }
        }
        add(statements, current, meaningful);
        return statements;
    }

    private static void add(List<String> statements, StringBuilder current, StringBuilder meaningful) {
        if (!meaningful.toString().isBlank()) {
            statements.add(current.toString().trim());
        }
        current.setLength(0);
        meaningful.setLength(0);
    }
}
