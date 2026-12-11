package subastas.cliente;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import subastas.contrato.Respuesta;

/**
 * Pone a prueba el servidor con varios postores automáticos («bots»), cada uno con SU PROPIA
 * conexión de socket, como si fueran personas distintas pujando a la vez.
 *
 * <p>Cada bot se registra (o inicia sesión), recarga saldo y, cada pocos segundos, elige una
 * subasta activa y puja el mínimo más un poco al azar.</p>
 */
public final class SimuladorSubastas implements AutoCloseable {

    private static final String CLAVE_BOTS = "bot123456";
    private static final BigDecimal RECARGA = new BigDecimal("50000.00");

    private final List<ClienteSocketSubastas> bots = new ArrayList<>();
    private final List<String> nombres = new ArrayList<>();
    private final Random azar = new Random();
    private final Consumer<String> registro;
    private ScheduledExecutorService ejecutor;

    public SimuladorSubastas(Consumer<String> registro) {
        this.registro = registro;
    }

    /** Conecta los bots y empieza a pujar cada {@code segundos} segundos. */
    public synchronized void iniciar(String host, int puerto, int cantidadBots, int segundos) throws IOException {
        if (ejecutor != null) {
            return;
        }
        for (int i = 1; i <= cantidadBots; i++) {
            String nombre = "bot" + i;
            ClienteSocketSubastas bot = new ClienteSocketSubastas();
            bot.conectar(host, puerto);
            bot.registrarUsuario(nombre, nombre + "@simulador.local", CLAVE_BOTS, "Postor automático " + i);
            Respuesta sesion = bot.iniciarSesion(nombre, CLAVE_BOTS);
            if (!sesion.ok()) {
                bot.close();
                throw new IOException("El bot " + nombre + " no pudo iniciar sesión: " + sesion.mensaje());
            }
            bot.recargarSaldo(RECARGA);
            bots.add(bot);
            nombres.add(nombre);
        }
        ejecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread hilo = new Thread(r, "simulador-subastas");
            hilo.setDaemon(true);
            return hilo;
        });
        ejecutor.scheduleWithFixedDelay(this::turno, 1, segundos, TimeUnit.SECONDS);
        registro.accept("Simulador iniciado con " + cantidadBots + " postores automáticos.");
    }

    public synchronized boolean estaActivo() {
        return ejecutor != null;
    }

    private void turno() {
        try {
            int indice = azar.nextInt(bots.size());
            ClienteSocketSubastas bot = bots.get(indice);
            List<Map<String, Object>> activas = bot.listarSubastas("active").datos();
            if (activas.isEmpty()) {
                return;
            }
            String id = String.valueOf(activas.get(azar.nextInt(activas.size())).get("id"));
            Map<String, Object> detalle = bot.verSubasta(id).primeraFila();
            Object minimo = detalle.get("min_next_bid");
            if (minimo == null) {
                return;
            }
            BigDecimal extra = BigDecimal.valueOf(azar.nextInt(5)).setScale(2, RoundingMode.UNNECESSARY);
            BigDecimal monto = new BigDecimal(minimo.toString()).add(extra);
            Respuesta r = bot.pujar(id, monto);
            registro.accept(nombres.get(indice) + ": " + r.mensaje());
        } catch (RuntimeException e) {
            registro.accept("Simulador: " + e.getMessage());
        }
    }

    @Override
    public synchronized void close() {
        if (ejecutor != null) {
            ejecutor.shutdownNow();
            ejecutor = null;
        }
        bots.forEach(ClienteSocketSubastas::close);
        bots.clear();
        nombres.clear();
    }
}
