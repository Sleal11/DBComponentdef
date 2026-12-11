package subastas.servidor;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.dbcomponent.api.DBComponent;

import subastas.contrato.EventoServidor;
import subastas.servidor.reglas.PublicadorEventos;

/**
 * Utilidades comunes de las pruebas que usan PostgreSQL.
 *
 * <p>Se conectan con las variables {@code DBCOMP_PG_HOST}, {@code DBCOMP_PG_USER} y
 * {@code DBCOMP_PG_PASSWORD} (las mismas del componente) a la base {@code subastas_prueba}, que
 * el propio {@link InicializadorBD} crea si no existe. Sin esas variables, las pruebas se
 * omiten.</p>
 */
final class EntornoPrueba {

    static final String BD_PRUEBA = "subastas_prueba";

    private EntornoPrueba() {
    }

    static ConfiguracionServidor configuracion(String nombreBd) {
        String host = System.getenv("DBCOMP_PG_HOST");
        assumeTrue(host != null && !host.isBlank(), "PostgreSQL no configurado (DBCOMP_PG_HOST): se omite");
        return new ConfiguracionServidor(0, host,
                Integer.parseInt(System.getenv().getOrDefault("DBCOMP_PG_PORT", "5432")),
                nombreBd,
                System.getenv().getOrDefault("DBCOMP_PG_USER", "postgres"),
                System.getenv().getOrDefault("DBCOMP_PG_PASSWORD", "postgres"),
                Path.of("config"));
    }

    /** @return la base de prueba lista y vacía (conserva las categorías) */
    static DBComponent baseLimpia() {
        DBComponent bd = new InicializadorBD(configuracion(BD_PRUEBA), m -> { }).preparar();
        bd.execute("TRUNCATE auction_status_history, payments_transactions, notifications, watchlist, autobids, "
                + "bids, auction_images, auctions, users CASCADE");
        return bd;
    }

    /** Reloj que solo avanza cuando la prueba lo pide. */
    static final class RelojAjustable extends Clock {
        private Instant ahora = Instant.parse("2026-12-11T15:00:00Z");

        void avanzar(Duration duracion) {
            ahora = ahora.plus(duracion);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zona) {
            return this;
        }

        @Override
        public Instant instant() {
            return ahora;
        }
    }

    /** Publicador que guarda los eventos para revisarlos. */
    static final class EventosGrabados implements PublicadorEventos {
        final List<EventoServidor> difundidos = new ArrayList<>();
        final List<EventoServidor> personales = new ArrayList<>();
        final List<UUID> destinatarios = new ArrayList<>();

        @Override
        public synchronized void difundir(EventoServidor evento) {
            difundidos.add(evento);
        }

        @Override
        public synchronized void enviarA(UUID usuario, EventoServidor evento) {
            personales.add(evento);
            destinatarios.add(usuario);
        }

        synchronized void limpiar() {
            difundidos.clear();
            personales.clear();
            destinatarios.clear();
        }
    }
}
