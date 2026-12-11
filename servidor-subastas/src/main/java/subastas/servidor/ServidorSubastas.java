package subastas.servidor;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.time.Clock;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import com.dbcomponent.api.DBComponent;

/**
 * Servidor de la plataforma de subastas en tiempo real.
 *
 * <p>Arranque: prepara PostgreSQL con {@link InicializadorBD}, abre el puerto (5000 por defecto)
 * y atiende a cada cliente en un hilo con {@link ManejadorCliente}. El {@link BusEventos} envía
 * los eventos en tiempo real y el {@link PlanificadorSubastas} cierra las subastas por tiempo.</p>
 *
 * <pre>
 *   cd servidor-subastas
 *   ../mvnw exec:java          (o: java -jar target/subastas-servidor.jar)
 * </pre>
 */
public final class ServidorSubastas implements AutoCloseable {

    private static final int MAX_CLIENTES = 64;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final DBComponent bd;
    private final BusEventos bus = new BusEventos();
    private final ManejadorContratoBD manejador;
    private final PlanificadorSubastas planificador;
    private final ServerSocket servidor;
    private final ExecutorService clientes = Executors.newFixedThreadPool(MAX_CLIENTES, r -> {
        Thread hilo = new Thread(r, "cliente-subastas");
        hilo.setDaemon(true);
        return hilo;
    });
    private final Consumer<String> registro;

    public ServidorSubastas(ConfiguracionServidor config, Clock reloj, Consumer<String> registro) throws IOException {
        this.registro = registro;
        this.bd = new InicializadorBD(config, registro).preparar();
        this.manejador = new ManejadorContratoBD(bd, reloj, bus, registro);
        this.servidor = new ServerSocket(config.puertoSocket());
        this.planificador = new PlanificadorSubastas(manejador, registro);
        Thread aceptador = new Thread(this::aceptarClientes, "aceptador-subastas");
        aceptador.setDaemon(true);
        aceptador.start();
        registro.accept("Servidor de subastas escuchando en el puerto " + puerto());
    }

    /** @return el puerto real (útil cuando se pide el 0 en las pruebas) */
    public int puerto() {
        return servidor.getLocalPort();
    }

    public ManejadorContratoBD manejador() {
        return manejador;
    }

    private void aceptarClientes() {
        while (!servidor.isClosed()) {
            try {
                Socket socket = servidor.accept();
                clientes.execute(new ManejadorCliente(socket, manejador, bus, registro));
            } catch (SocketException e) {
                return;   // el servidor se cerró
            } catch (IOException e) {
                registro.accept("No se pudo aceptar un cliente: " + e.getMessage());
            }
        }
    }

    @Override
    public void close() {
        planificador.close();
        try {
            servidor.close();
        } catch (IOException ignorada) {
            // ya cerrado
        }
        clientes.shutdownNow();
        bd.close();
        registro.accept("Servidor detenido.");
    }

    public static void main(String[] args) throws Exception {
        Consumer<String> consola = mensaje -> System.out.println("[" + LocalTime.now().format(HORA) + "] " + mensaje);
        ServidorSubastas servidor = new ServidorSubastas(ConfiguracionServidor.desdeEntorno(), Clock.systemDefaultZone(), consola);
        Runtime.getRuntime().addShutdownHook(new Thread(servidor::close));
        Thread.currentThread().join();
    }
}
