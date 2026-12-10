package com.subastas.servidor.red;

import com.subastas.protocolo.mensajes.CanalMensajes;
import com.subastas.protocolo.mensajes.CodecProtocolo;
import com.subastas.protocolo.mensajes.Mensaje;
import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;
import com.subastas.servidor.negocio.MotorSubastas;
import com.subastas.servidor.negocio.OyenteMotor;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Servidor TCP: acepta clientes en un {@link ServerSocket}, atiende a cada uno en su propio hilo y
 * reenvía a todos los eventos del motor (subasta creada, nueva puja, subasta cerrada).
 */
public final class ServidorSubastas implements AutoCloseable {

    /** Máximo de clientes conectados a la vez. */
    public static final int MAX_CLIENTES = 200;

    private final MotorSubastas motor;
    private final int puertoPedido;
    private final MonitorServidor monitor;
    private final CodecProtocolo codec = new CodecProtocolo();
    private final Set<ConexionCliente> conexiones = ConcurrentHashMap.newKeySet();
    private final OyenteMotor difusor = this::difundir;
    private final AtomicInteger contador = new AtomicInteger();
    private ExecutorService hilos;
    private ServerSocket servidor;
    private Thread aceptador;

    /**
     * @param motor   motor de subastas
     * @param puerto  puerto TCP (0 = uno libre cualquiera)
     * @param monitor dónde informar de lo que ocurre
     */
    public ServidorSubastas(MotorSubastas motor, int puerto, MonitorServidor monitor) {
        this.motor = Objects.requireNonNull(motor, "motor");
        this.puertoPedido = puerto;
        this.monitor = monitor == null ? MonitorServidor.NINGUNO : monitor;
    }

    /**
     * Abre el puerto y empieza a aceptar clientes.
     *
     * @throws IOException si el puerto está ocupado
     */
    public synchronized void iniciar() throws IOException {
        if (servidor != null) {
            throw new IllegalStateException("El servidor ya está iniciado.");
        }
        servidor = new ServerSocket(puertoPedido);
        hilos = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "cliente-" + contador.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        motor.agregarOyente(difusor);
        aceptador = new Thread(this::aceptar, "aceptador");
        aceptador.setDaemon(true);
        aceptador.start();
        monitor.registro("Servidor escuchando en el puerto " + getPuerto() + ".");
    }

    /**
     * @return puerto en el que escucha
     */
    public synchronized int getPuerto() {
        return servidor == null ? puertoPedido : servidor.getLocalPort();
    }

    /**
     * @return conexiones activas, como {@code usuario @ ip:puerto}
     */
    public List<String> clientesConectados() {
        List<String> lista = new ArrayList<>();
        for (ConexionCliente c : conexiones) {
            Usuario u = c.usuario();
            lista.add((u == null ? "(sin identificar)" : u.nombre()) + " @ " + c.direccion());
        }
        lista.sort(null);
        return lista;
    }

    private void aceptar() {
        ServerSocket ss;
        synchronized (this) {
            ss = servidor;
        }
        while (!ss.isClosed()) {
            try {
                Socket socket = ss.accept();
                socket.setTcpNoDelay(true);
                if (conexiones.size() >= MAX_CLIENTES) {
                    monitor.registro("Conexión rechazada: se alcanzó el máximo de " + MAX_CLIENTES + " clientes.");
                    socket.close();
                    continue;
                }
                CanalMensajes canal = new CanalMensajes(socket, codec);
                ConexionCliente[] ref = new ConexionCliente[1];
                ref[0] = new ConexionCliente(canal, motor, codec, monitor, () -> conexiones.remove(ref[0]));
                conexiones.add(ref[0]);
                hilos.execute(ref[0]);
            } catch (SocketException e) {
                break;   // el servidor se detuvo
            } catch (IOException e) {
                monitor.registro("Error al aceptar una conexión: " + e.getMessage());
            }
        }
    }

    private void difundir(TipoEvento tipo, ResumenSubasta subasta) {
        Mensaje evento = Mensaje.evento(tipo, codec.aDatos(subasta));
        monitor.mensaje("*", false, codec.codificar(evento));
        for (ConexionCliente c : conexiones) {
            try {
                c.enviar(evento);
            } catch (IOException e) {
                c.cerrar();   // su hilo detectará el cierre y la quitará
            }
        }
    }

    /** Deja de aceptar clientes y cierra todas las conexiones. Llamarlo dos veces no tiene efecto. */
    public synchronized void detener() {
        if (servidor == null) {
            return;
        }
        motor.quitarOyente(difusor);
        try {
            servidor.close();
        } catch (IOException e) {
            // ya estaba cerrado
        }
        conexiones.forEach(ConexionCliente::cerrar);
        hilos.shutdown();
        servidor = null;
        monitor.registro("Servidor detenido.");
    }

    @Override
    public void close() {
        detener();
    }
}
