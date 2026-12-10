package com.subastas.servidor.negocio;

import com.subastas.protocolo.Dinero;

import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Revisa periódicamente las subastas y cierra las que llegaron a su hora de cierre (con su ganador).
 */
public final class CierreAutomatico implements AutoCloseable {

    private final MotorSubastas motor;
    private final Consumer<String> registro;
    private final ScheduledExecutorService planificador;

    /**
     * @param motor    motor de subastas
     * @param registro dónde informar de los cierres y errores
     */
    public CierreAutomatico(MotorSubastas motor, Consumer<String> registro) {
        this.motor = Objects.requireNonNull(motor, "motor");
        this.registro = Objects.requireNonNull(registro, "registro");
        this.planificador = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "cierre-automatico");
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * @param periodoMs cada cuántos milisegundos se revisa
     */
    public void iniciar(long periodoMs) {
        planificador.scheduleWithFixedDelay(this::revisar, 0, periodoMs, TimeUnit.MILLISECONDS);
    }

    private void revisar() {
        try {
            motor.cerrarVencidas().forEach(r -> registro.accept("Cerró la subasta #" + r.id() + " «" + r.titulo()
                    + "»: " + (r.ganador() == null ? "sin pujas, no hay ganador."
                    : "ganó " + r.ganador() + " con " + Dinero.formatear(r.montoActual()) + ".")));
        } catch (RuntimeException e) {
            registro.accept("Error al cerrar subastas: " + e.getMessage());
        }
    }

    @Override
    public void close() {
        planificador.shutdownNow();
    }
}
