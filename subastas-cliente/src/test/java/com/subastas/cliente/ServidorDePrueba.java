package com.subastas.cliente;

import com.dbcomponent.api.ConnectionConfig;
import com.subastas.servidor.Arranque;
import com.subastas.servidor.ServidorEnMarcha;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Un servidor de subastas real (SQLite en una carpeta temporal, puerto libre) con un reloj que
 * avanza cuando la prueba lo pide. Solo las pruebas del cliente lo usan; el código del cliente no
 * conoce el servidor.
 */
public final class ServidorDePrueba implements AutoCloseable {

    /** Hora inicial fija. */
    public static final long INICIO = 1_700_000_000_000L;

    private final Reloj reloj = new Reloj();
    private final ServidorEnMarcha servidor;

    /**
     * @param carpeta carpeta temporal para la base SQLite
     */
    public ServidorDePrueba(Path carpeta) {
        try {
            servidor = Arranque.arrancar(ConnectionConfig.builder("sqlite")
                    .database(carpeta.resolve("subastas.db").toString()).build(), 0, null, reloj);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** @return el servidor en marcha */
    public ServidorEnMarcha get() {
        return servidor;
    }

    /** @return puerto en el que escucha */
    public int puerto() {
        return servidor.getPuerto();
    }

    /**
     * @param tiempo cuánto adelantar el reloj del servidor
     */
    public void avanzar(Duration tiempo) {
        reloj.ms.addAndGet(tiempo.toMillis());
    }

    @Override
    public void close() {
        servidor.detener();
    }

    private static final class Reloj extends Clock {
        final AtomicLong ms = new AtomicLong(INICIO);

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
}
