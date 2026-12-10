package com.subastas.cliente.simulacion;

import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.Dinero;
import com.subastas.protocolo.ServicioSubastas;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Varios postores automáticos que pujan a la vez, cada uno con su propia sesión: sirve para ver
 * la competencia en vivo y para someter al servidor (y a DBComponent) a carga concurrente.
 *
 * <p>Solo conoce el contrato {@link ServicioSubastas}: recibe una fábrica de sesiones, así que
 * funciona igual con el cliente remoto (por socket) que con una sesión local.</p>
 *
 * <p>Cada postor tiene un <b>presupuesto</b> por subasta (entre 1,5 y 4 veces el precio inicial):
 * cuando la puja mínima lo supera, deja de pujar en ella. Así las subastas terminan.</p>
 */
public final class SimuladorPostores implements AutoCloseable {

    private final Supplier<ServicioSubastas> fabrica;
    private final int cantidad;
    private final long pausaMs;
    private final Consumer<String> registro;
    private final AtomicBoolean activo = new AtomicBoolean();
    private final AtomicInteger aceptadas = new AtomicInteger();
    private final AtomicInteger rechazadas = new AtomicInteger();
    private final List<Postor> postores = new ArrayList<>();
    private ExecutorService hilos;

    /**
     * @param fabrica  crea una sesión nueva para cada postor
     * @param cantidad número de postores (1 a 50)
     * @param pausaMs  pausa media entre dos intentos de un postor
     * @param registro recibe una línea por cada puja (puede ser {@code null})
     */
    public SimuladorPostores(Supplier<ServicioSubastas> fabrica, int cantidad, long pausaMs,
                             Consumer<String> registro) {
        if (cantidad < 1 || cantidad > 50) {
            throw new IllegalArgumentException("La cantidad de postores debe estar entre 1 y 50.");
        }
        this.fabrica = Objects.requireNonNull(fabrica, "fabrica");
        this.cantidad = cantidad;
        this.pausaMs = Math.max(10, pausaMs);
        this.registro = registro == null ? s -> { } : registro;
    }

    /**
     * Crea las sesiones (postor1, postor2...) y los pone a pujar.
     *
     * @throws SubastaException si alguna sesión no puede iniciarse
     */
    public synchronized void iniciar() {
        if (activo.get()) {
            throw new IllegalStateException("El simulador ya está en marcha.");
        }
        List<ServicioSubastas> abiertas = new ArrayList<>();
        List<Postor> nuevos = new ArrayList<>();
        try {
            for (int i = 1; i <= cantidad; i++) {
                ServicioSubastas s = fabrica.get();
                abiertas.add(s);
                nuevos.add(new Postor(s, s.iniciarSesion("postor" + i)));
            }
        } catch (RuntimeException e) {
            abiertas.forEach(SimuladorPostores::cerrarSinError);
            throw e;
        }
        postores.addAll(nuevos);
        registro.accept("Simulador: " + cantidad + " postores automáticos en marcha.");
        activo.set(true);
        hilos = Executors.newFixedThreadPool(cantidad, r -> {
            Thread t = new Thread(r, "postor");
            t.setDaemon(true);
            return t;
        });
        for (int i = 0; i < postores.size(); i++) {
            Postor p = postores.get(i);
            long semilla = 31L * (i + 1);
            hilos.execute(() -> pujarMientrasActivo(p.sesion(), p.usuario(), new Random(semilla)));
        }
    }

    /** Detiene a los postores y cierra sus sesiones. */
    public synchronized void detener() {
        if (!activo.getAndSet(false)) {
            return;
        }
        hilos.shutdownNow();
        try {
            hilos.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        postores.forEach(p -> cerrarSinError(p.sesion()));
        postores.clear();
        registro.accept("Simulador detenido: " + aceptadas.get() + " pujas aceptadas, " + rechazadas.get()
                + " rechazadas.");
    }

    /** @return {@code true} mientras está en marcha */
    public boolean estaActivo() {
        return activo.get();
    }

    /** @return pujas aceptadas por el servidor */
    public int getAceptadas() {
        return aceptadas.get();
    }

    /** @return pujas rechazadas (alguien pujó antes, etc.) */
    public int getRechazadas() {
        return rechazadas.get();
    }

    @Override
    public void close() {
        detener();
    }

    // ------------------------------------------------------------------ comportamiento de un postor

    private void pujarMientrasActivo(ServicioSubastas sesion, Usuario yo, Random azar) {
        while (activo.get() && !Thread.currentThread().isInterrupted()) {
            try {
                intentarUnaPuja(sesion, yo, azar);
                Thread.sleep(pausaMs / 2 + azar.nextLong(pausaMs));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (SubastaException e) {
                if (e.getCodigo() == CodigoError.SIN_CONEXION) {
                    registro.accept("Simulador: " + yo.nombre() + " perdió la conexión.");
                    return;
                }
            }
        }
    }

    private void intentarUnaPuja(ServicioSubastas sesion, Usuario yo, Random azar) {
        List<ResumenSubasta> candidatas = sesion.listarSubastas().stream()
                .filter(s -> s.estado() == EstadoSubasta.ABIERTA)
                .filter(s -> !s.vendedor().equals(yo.nombre()))
                .filter(s -> !yo.nombre().equals(s.mejorPostor()))
                .filter(s -> s.pujaMinima() <= presupuesto(yo, s))
                .toList();
        if (candidatas.isEmpty()) {
            return;
        }
        ResumenSubasta s = candidatas.get(azar.nextInt(candidatas.size()));
        // A veces puja un poco más que el mínimo, como haría una persona.
        long extra = azar.nextInt(4) == 0 ? s.incrementoMinimo() * azar.nextInt(1, 4) : 0;
        long monto = Math.min(s.pujaMinima() + extra, presupuesto(yo, s));
        try {
            sesion.pujar(s.id(), monto);
            aceptadas.incrementAndGet();
            registro.accept(yo.nombre() + " pujó " + Dinero.formatear(monto) + " en #" + s.id() + " «" + s.titulo() + "»");
        } catch (SubastaException e) {
            if (e.getCodigo() == CodigoError.SIN_CONEXION) {
                throw e;
            }
            rechazadas.incrementAndGet();   // otro postor se adelantó: es lo esperado en una subasta
        }
    }

    /** Presupuesto fijo de cada postor para cada subasta (entre 1,5 y 4 veces el precio inicial). */
    static long presupuesto(Usuario postor, ResumenSubasta s) {
        long h = Math.floorMod(Objects.hash(postor.nombre(), s.id()), 1000);   // 0..999
        return s.precioInicial() * (1500 + h * 5 / 2) / 1000;
    }

    /** Una sesión y el usuario con el que inició. */
    private record Postor(ServicioSubastas sesion, Usuario usuario) {
    }

    private static void cerrarSinError(ServicioSubastas s) {
        try {
            s.cerrarSesion();
        } catch (RuntimeException e) {
            // ya estaba cerrada
        }
    }
}
