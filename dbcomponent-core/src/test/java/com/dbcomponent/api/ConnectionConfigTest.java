package com.dbcomponent.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConnectionConfigTest {

    @Test
    void normalizesDatabaseType() {
        assertEquals("postgresql", ConnectionConfig.builder("  PostgreSQL ").build().getDatabaseType());
    }

    @Test
    void toStringHidesPassword() {
        String text = ConnectionConfig.builder("postgresql").password("secreto").build().toString();
        assertFalse(text.contains("secreto"));
        assertTrue(text.contains("****"));
    }

    @Test
    void propertiesAreImmutable() {
        ConnectionConfig config = ConnectionConfig.builder("sqlite").property("a", "b").build();
        assertThrows(UnsupportedOperationException.class, () -> config.getProperties().put("x", "y"));
    }
}
