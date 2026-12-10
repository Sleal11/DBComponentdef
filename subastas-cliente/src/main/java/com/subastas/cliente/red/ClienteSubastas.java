package com.subastas.cliente.red;

import com.fasterxml.jackson.databind.JsonNode;
import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.EscuchaSubastas;
import com.subastas.protocolo.ServicioSubastas;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.mensajes.CanalMensajes;
import com.subastas.protocolo.mensajes.CodecProtocolo;
import com.subastas.protocolo.mensajes.Mensaje;
import com.subastas.protocolo.mensajes.Operacion;
import com.subastas.protocolo.mensajes.Peticiones;
import com.subastas.protocolo.modelo.DetalleSubasta;
import com.subastas.protocolo.modelo.EstadoCierre;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.OfertaMaxima;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResultadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Cliente remoto del simulacro: implementa el <b>mismo contrato</b> {@link ServicioSubastas} que la
 * sesión del servidor, pero cada llamada viaja por el socket como un mensaje JSON. Quien lo usa
 * (la ventana, el simulador de postores, las pruebas) no nota la diferencia: es un <i>proxy</i>.
 *
 * <p>Un hilo lector recibe todo lo que envía el servidor: las <b>respuestas</b> se entregan a la
 * llamada que las espera (por su {@code id}) y los <b>eventos</b> se reparten a los oyentes desde
 * otro hilo, para que un oyente pueda llamar al servicio sin bloquear la lectura.</p>
 *
 * <p>Es seguro usarlo desde varios hilos a la vez.</p>
 */
public final class ClienteSubastas implements ServicioSubastas {

    /** Tiempo máximo para conectar. */
    public static final Duration ESPERA_CONEXION = Duration.ofSeconds(5);
    /** Tiempo máximo de espera de cada respuesta. */
    public static final Duration ESPERA_RESPUESTA = Duration.ofSeconds(15);

    private final CodecProtocolo codec = new CodecProtocolo();
    private final CanalMensajes canal;
    private final String servidor;
    private final AtomicLong siguienteId = new AtomicLong(1);
    private final Map<Long, CompletableFuture<Mensaje>> pendientes = new ConcurrentHashMap<>();
    private final List<EscuchaSubastas> oyentes = new CopyOnWriteArrayList<>();
    private final List<EscuchaTrafico> trafico = new CopyOnWriteArrayList<>();
    private final ExecutorService avisos = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "cliente-avisos");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean conectado = new AtomicBoolean(true);
    private final AtomicBoolean cerradoPorMi = new AtomicBoolean(false);
    private volatile Usuario usuario;

    private ClienteSubastas(Socket socket, String servidor) throws IOException {
        this.canal = new CanalMensajes(socket, codec);
        this.servidor = servidor;
        Thread lector = new Thread(this::leer, "cliente-lector");
        lector.setDaemon(true);
        lector.start();
    }

    /**
     * Abre la conexión con el servidor (aún sin iniciar sesión).
     *
     * @param host   nombre o IP del servidor
     * @param puerto puerto TCP
     * @return el cliente conectado
     * @throws SubastaException con {@link CodigoError#SIN_CONEXION} si no se puede conectar
     */
    public static ClienteSubastas conectar(String host, int puerto) {
        Objects.requireNonNull(host, "host");
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, puerto), (int) ESPERA_CONEXION.toMillis());
            socket.setTcpNoDelay(true);
            return new ClienteSubastas(socket, host + ":" + puerto);
        } catch (IOException | IllegalArgumentException e) {
            try {
                socket.close();
            } catch (IOException ignorada) {
                // nada más que hacer
            }
            throw new SubastaException(CodigoError.SIN_CONEXION,
                    "No se pudo conectar con el servidor " + host + ":" + puerto + " (" + e.getMessage() + ").", e);
        }
    }

    // ------------------------------------------------------------------ oyentes

    /**
     * @param oyente recibirá los eventos del servidor (y el aviso de conexión perdida)
     */
    public void agregarOyente(EscuchaSubastas oyente) {
        oyentes.add(Objects.requireNonNull(oyente, "oyente"));
    }

    /**
     * @param oyente oyente a quitar
     */
    public void quitarOyente(EscuchaSubastas oyente) {
        oyentes.remove(oyente);
    }

    /**
     * @param oyente recibirá cada línea JSON enviada o recibida (para mostrar el tráfico)
     */
    public void agregarOyenteTrafico(EscuchaTrafico oyente) {
        trafico.add(Objects.requireNonNull(oyente, "oyente"));
    }

    /** @return {@code true} mientras la conexión siga abierta */
    public boolean estaConectado() {
        return conectado.get();
    }

    /** @return {@code host:puerto} del servidor */
    public String getServidor() {
        return servidor;
    }

    /** @return el usuario con el que se inició sesión, o {@code null} */
    public Usuario getUsuario() {
        return usuario;
    }

    // ------------------------------------------------------------------ contrato

    @Override
    public Usuario iniciarSesion(String nombre) {
        Usuario u = pedir(Operacion.INICIAR_SESION, new Peticiones.Sesion(nombre), Usuario.class);
        usuario = u;
        return u;
    }

    @Override
    public List<ResumenSubasta> listarSubastas() {
        return codec.leerLista(pedir(Operacion.LISTAR_SUBASTAS, null), ResumenSubasta.class);
    }

    @Override
    public DetalleSubasta verSubasta(long subastaId) {
        return pedir(Operacion.VER_SUBASTA, new Peticiones.Subasta(subastaId), DetalleSubasta.class);
    }

    @Override
    public ResumenSubasta crearSubasta(NuevaSubasta datos) {
        if (datos == null) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS, "Faltan los datos de la subasta.");
        }
        datos.validar();   // se avisa antes de viajar; el servidor vuelve a validar
        return pedir(Operacion.CREAR_SUBASTA, datos, ResumenSubasta.class);
    }

    @Override
    public Puja pujar(long subastaId, long monto) {
        return pedir(Operacion.PUJAR, new Peticiones.Pujar(subastaId, monto), Puja.class);
    }

    @Override
    public OfertaMaxima consultarMontoMasAlto(long subastaId) {
        return pedir(Operacion.MONTO_MAS_ALTO, new Peticiones.Subasta(subastaId), OfertaMaxima.class);
    }

    @Override
    public ResultadoSubasta consultarGanador(long subastaId) {
        return pedir(Operacion.GANADOR, new Peticiones.Subasta(subastaId), ResultadoSubasta.class);
    }

    @Override
    public EstadoCierre consultarCierre(long subastaId) {
        return pedir(Operacion.CIERRE, new Peticiones.Subasta(subastaId), EstadoCierre.class);
    }

    /** Avisa al servidor (si sigue conectado) y cierra la conexión. Se puede llamar varias veces. */
    @Override
    public void cerrarSesion() {
        if (!cerradoPorMi.compareAndSet(false, true)) {
            return;
        }
        if (conectado.get()) {
            try {
                pedir(Operacion.CERRAR_SESION, null);
            } catch (SubastaException e) {
                // El servidor ya no responde: se cierra igual.
            }
        }
        desconectar();
    }

    // ------------------------------------------------------------------ envío y recepción

    private <T> T pedir(Operacion op, Object datos, Class<T> tipo) {
        return codec.leer(pedir(op, datos), tipo);
    }

    /** Envía la petición y espera su respuesta; un error del servidor se relanza con su código. */
    private JsonNode pedir(Operacion op, Object datos) {
        if (!conectado.get()) {
            throw sinConexion("La conexión con el servidor está cerrada.", null);
        }
        long id = siguienteId.getAndIncrement();
        CompletableFuture<Mensaje> futura = new CompletableFuture<>();
        pendientes.put(id, futura);
        try {
            String linea = canal.enviar(Mensaje.peticion(id, op, codec.aDatos(datos)));
            avisarTrafico(true, linea);
            Mensaje r = futura.get(ESPERA_RESPUESTA.toMillis(), TimeUnit.MILLISECONDS);
            if (Boolean.TRUE.equals(r.ok())) {
                return r.datos();
            }
            CodigoError codigo = r.error() == null ? CodigoError.ERROR_SERVIDOR : r.error().codigo();
            throw new SubastaException(codigo, r.error() == null ? "Error sin detalle." : r.error().mensaje());
        } catch (IOException e) {
            desconectar();
            throw sinConexion("Se perdió la conexión con el servidor.", e);
        } catch (ExecutionException e) {
            throw sinConexion("Se perdió la conexión con el servidor.", e.getCause());
        } catch (TimeoutException e) {
            throw sinConexion("El servidor no respondió a tiempo.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw sinConexion("Se interrumpió la espera de la respuesta.", e);
        } finally {
            pendientes.remove(id);
        }
    }

    private void leer() {
        try {
            String linea;
            while ((linea = canal.recibirLinea()) != null) {
                if (linea.isBlank()) {
                    continue;
                }
                avisarTrafico(false, linea);
                Mensaje m;
                try {
                    m = codec.decodificar(linea);
                } catch (SubastaException e) {
                    continue;   // línea que no se entiende: se ignora y se sigue leyendo
                }
                if (m.esEvento()) {
                    repartirEvento(m);
                } else if (m.id() != null) {
                    CompletableFuture<Mensaje> futura = pendientes.get(m.id());
                    if (futura != null) {
                        futura.complete(m);
                    }
                }
            }
        } catch (IOException e) {
            // conexión cerrada o caída
        }
        boolean inesperado = !cerradoPorMi.get();
        desconectar();
        if (inesperado) {
            ejecutarAviso(() -> oyentes.forEach(EscuchaSubastas::conexionPerdida));
        }
        avisos.shutdown();
    }

    private void repartirEvento(Mensaje m) {
        ResumenSubasta subasta;
        try {
            subasta = codec.leer(m.datos(), ResumenSubasta.class);
        } catch (SubastaException e) {
            return;
        }
        ejecutarAviso(() -> {
            for (EscuchaSubastas oyente : oyentes) {
                try {
                    oyente.subastaActualizada(m.evento(), subasta);
                } catch (RuntimeException e) {
                    // un oyente con problemas no impide avisar a los demás
                }
            }
        });
    }

    private void ejecutarAviso(Runnable aviso) {
        try {
            avisos.execute(aviso);
        } catch (java.util.concurrent.RejectedExecutionException e) {
            // ya se cerró
        }
    }

    private void avisarTrafico(boolean enviado, String linea) {
        for (EscuchaTrafico t : trafico) {
            try {
                t.linea(enviado, linea);
            } catch (RuntimeException e) {
                // no debe afectar a la comunicación
            }
        }
    }

    private void desconectar() {
        if (conectado.getAndSet(false)) {
            canal.close();
        }
        SubastaException fin = sinConexion("Se perdió la conexión con el servidor.", null);
        pendientes.values().forEach(f -> f.completeExceptionally(fin));
    }

    private static SubastaException sinConexion(String mensaje, Throwable causa) {
        return new SubastaException(CodigoError.SIN_CONEXION, mensaje, causa);
    }

    /** Recibe cada línea del protocolo, para mostrar el tráfico. */
    @FunctionalInterface
    public interface EscuchaTrafico {
        /**
         * @param enviado {@code true} si la envió este cliente; {@code false} si llegó del servidor
         * @param linea   JSON
         */
        void linea(boolean enviado, String linea);
    }
}
