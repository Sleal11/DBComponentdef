package com.dbcomponent.gui.util;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Convierte el texto que el usuario escribe en el campo "Parámetros" en valores Java.
 *
 * <p>Formato: valores separados por comas.</p>
 * <ul>
 *   <li>{@code 'texto'} → texto (las comillas permiten incluir comas; {@code ''} es una comilla)</li>
 *   <li>{@code 42} → número entero; {@code 3.14} → número decimal</li>
 *   <li>{@code true}/{@code false} → booleano; {@code null} → NULL</li>
 *   <li>cualquier otra cosa → texto tal cual</li>
 * </ul>
 * Ejemplo: {@code 1, 'Pérez, Ana', null, 25.50}
 */
public final class ParameterParser {

    private static final Pattern INTEGER = Pattern.compile("[-+]?\\d+");
    private static final Pattern DECIMAL = Pattern.compile("[-+]?\\d*\\.\\d+");

    private ParameterParser() {
    }

    /**
     * @param text texto escrito por el usuario
     * @return valores en orden (vacío si el texto está en blanco)
     * @throws IllegalArgumentException si hay una comilla sin cerrar
     */
    public static Object[] parse(String text) {
        if (text == null || text.isBlank()) {
            return new Object[0];
        }
        List<Object> values = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        boolean inQuotes = false;
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\'') {
                if (inQuotes && i + 1 < text.length() && text.charAt(i + 1) == '\'') {
                    token.append('\'');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                    quoted = true;
                }
            } else if (c == ',' && !inQuotes) {
                values.add(convert(token.toString(), quoted));
                token.setLength(0);
                quoted = false;
            } else {
                token.append(c);
            }
        }
        if (inQuotes) {
            throw new IllegalArgumentException("Parámetros: hay una comilla simple sin cerrar.");
        }
        values.add(convert(token.toString(), quoted));
        return values.toArray();
    }

    private static Object convert(String raw, boolean quoted) {
        if (quoted) {
            return raw.strip();
        }
        String value = raw.trim();
        if (value.equalsIgnoreCase("null")) {
            return null;
        }
        if (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("false")) {
            return Boolean.valueOf(value);
        }
        if (INTEGER.matcher(value).matches()) {
            long number = Long.parseLong(value.replace("+", ""));
            return number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE ? (Object) (int) number : (Object) number;
        }
        if (DECIMAL.matcher(value).matches()) {
            return new BigDecimal(value);
        }
        return value;
    }
}
