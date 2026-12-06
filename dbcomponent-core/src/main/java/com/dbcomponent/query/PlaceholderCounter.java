package com.dbcomponent.query;

/**
 * Cuenta los marcadores de parámetro {@code ?} de una sentencia SQL, ignorando los que aparecen
 * dentro de literales de texto ({@code '...'}), identificadores entre comillas ({@code "..."}) y
 * comentarios ({@code -- ...} y {@code /* ... * /}).
 */
final class PlaceholderCounter {

    private PlaceholderCounter() {
    }

    static int count(String sql) {
        int count = 0;
        int i = 0;
        int n = sql.length();
        while (i < n) {
            char c = sql.charAt(i);
            if (c == '\'' || c == '"') {
                int end = sql.indexOf(c, i + 1);
                i = end < 0 ? n : end + 1;          // '' dentro de un literal se trata como cierre+apertura
            } else if (c == '-' && i + 1 < n && sql.charAt(i + 1) == '-') {
                int end = sql.indexOf('\n', i);
                i = end < 0 ? n : end + 1;
            } else if (c == '/' && i + 1 < n && sql.charAt(i + 1) == '*') {
                int end = sql.indexOf("*/", i + 2);
                i = end < 0 ? n : end + 2;
            } else {
                if (c == '?') {
                    count++;
                }
                i++;
            }
        }
        return count;
    }
}
