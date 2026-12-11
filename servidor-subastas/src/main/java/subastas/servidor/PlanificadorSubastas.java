package subastas.servidor;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Reloj de la plataforma: cada segundo pide a {@link ManejadorContratoBD} que active, avise y
 * cierre las subastas según su hora. Así una subasta termina aunque nadie esté conectado.
 */
final class PlanificadorSubastas implements AutoCloseable {

    private final ScheduledExecutorService ejecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread hilo = new Thread(r, "planificador-subastas");
        hilo.setDaemon(true);
        return hilo;
    });

    PlanificadorSubastas(ManejadorContratoBD manejador, Consumer<String> registro) {
        ejecutor.scheduleWithFixedDelay(() -> {
            try {
                manejador.procesarVencimientos();
            } catch (RuntimeException e) {
                // nunca dejar morir el planificador por un fallo puntual
                registro.accept("Fallo del planificador: " + e.getMessage());
            }
        }, 1, 1, TimeUnit.SECONDS);
    }

    @Override
    public void close() {
        ejecutor.shutdownNow();
    }
}
