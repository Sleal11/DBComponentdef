package com.subastas.servidor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

/** Reloj que solo avanza cuando la prueba lo pide: permite probar el cierre sin esperar. */
public final class RelojControlado extends Clock {

    private final AtomicLong ms;

    /**
     * @param inicioMs hora inicial (ms desde 1970)
     */
    public RelojControlado(long inicioMs) {
        this.ms = new AtomicLong(inicioMs);
    }

    /**
     * @param tiempo cuánto avanzar
     */
    public void avanzar(Duration tiempo) {
        ms.addAndGet(tiempo.toMillis());
    }

    @Override
    public long millis() {
        return ms.get();
    }

    @Override
    public Instant instant() {
        return Instant.ofEpochMilli(millis());
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }
}
