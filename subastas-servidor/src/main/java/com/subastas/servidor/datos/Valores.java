package com.subastas.servidor.datos;

import com.dbcomponent.api.QueryResult;

/**
 * Convierte los valores que devuelve DBComponent a tipos Java concretos. Cada driver devuelve los
 * números con un tipo distinto (por ejemplo {@code COUNT(*)} es {@code Long} en PostgreSQL e
 * {@code Integer} en SQLite), así que se normalizan aquí.
 */
final class Valores {

    private Valores() {
    }

    static long aLong(Object valor) {
        if (valor instanceof Number n) {
            return n.longValue();
        }
        if (valor == null) {
            throw new IllegalStateException("Se esperaba un número y la base de datos devolvió NULL.");
        }
        return Long.parseLong(valor.toString().trim());
    }

    static Long aLongONulo(Object valor) {
        return valor == null ? null : aLong(valor);
    }

    static String aTexto(Object valor) {
        return valor == null ? null : valor.toString();
    }

    static long largo(QueryResult r, int fila, String columna) {
        return aLong(r.getValue(fila, columna));
    }

    static String texto(QueryResult r, int fila, String columna) {
        return aTexto(r.getValue(fila, columna));
    }
}
