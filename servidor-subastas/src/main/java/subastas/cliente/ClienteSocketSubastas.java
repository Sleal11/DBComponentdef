package subastas.cliente;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import subastas.contrato.AccionContrato;
import subastas.contrato.DatosSubasta;
import subastas.contrato.EventoServidor;
import subastas.contrato.MensajeProtocolo;
import subastas.contrato.Parametros;
import subastas.contrato.ProtocoloJson;
import subastas.contrato.Respuesta;
import subastas.contrato.ServicioSubastas;
import subastas.contrato.Solicitud;

/**
 * Implementación del contrato {@link ServicioSubastas} del lado del cliente: cada método arma una
 * {@link Solicitud}, la envía por el socket y espera su {@link Respuesta}.
 *
 * <p>Un hilo lector recibe todo lo que llega del servidor: las respuestas completan la petición
 * pendiente con el mismo {@code idSolicitud} y los eventos se pasan al oyente registrado. Por eso
 * la interfaz puede recibir pujas de otros mientras espera su propia respuesta.</p>
 */
public class ClienteSocketSubastas implements ServicioSubastas, AutoCloseable {

    public static final String HOST_PREDETERMINADO = "localhost";
    public static final int PUERTO_PREDETERMINADO = 5000;
    private static final int ESPERA_SEGUNDOS = 15;

    private final Map<String, CompletableFuture<Respuesta>> pendientes = new ConcurrentHashMap<>();
    private volatile Consumer<EventoServidor> oyenteEventos = evento -> { };
    private volatile Consumer<Boolean> oyenteConexion = conectado -> { };
    private Socket socket;
    private PrintWriter salida;

    /** Abre la conexión y arranca el hilo lector. */
    public synchronized void conectar(String host, int puerto) throws IOException {
        if (estaConectado()) {
            return;
        }
        Socket nuevo = new Socket();
        nuevo.connect(new InetSocketAddress(host, puerto), 5000);
        socket = nuevo;
        salida = new PrintWriter(new OutputStreamWriter(nuevo.getOutputStream(), StandardCharsets.UTF_8), true);
        BufferedReader entrada = new BufferedReader(new InputStreamReader(nuevo.getInputStream(), StandardCharsets.UTF_8));
        Thread lector = new Thread(() -> leer(entrada), "lector-subastas");
        lector.setDaemon(true);
        lector.start();
        oyenteConexion.accept(true);
    }

    public synchronized boolean estaConectado() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    public void setOyenteEventos(Consumer<EventoServidor> oyente) {
        this.oyenteEventos = oyente == null ? evento -> { } : oyente;
    }

    public void setOyenteConexion(Consumer<Boolean> oyente) {
        this.oyenteConexion = oyente == null ? conectado -> { } : oyente;
    }

    @Override
    public synchronized void close() {
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignorada) {
                // ya cerrado
            }
        }
    }

    // ------------------------------------------------------------------ Contrato

    @Override
    public Respuesta registrarUsuario(String usuario, String correo, String clave, String nombreCompleto) {
        return enviar(AccionContrato.REGISTRAR_USUARIO, Parametros.USUARIO, usuario, Parametros.CORREO, correo,
                Parametros.CLAVE, clave, Parametros.NOMBRE_COMPLETO, nombreCompleto);
    }

    @Override
    public Respuesta iniciarSesion(String usuario, String clave) {
        return enviar(AccionContrato.INICIAR_SESION, Parametros.USUARIO, usuario, Parametros.CLAVE, clave);
    }

    @Override
    public Respuesta cerrarSesion() {
        return enviar(AccionContrato.CERRAR_SESION);
    }

    @Override
    public Respuesta verPerfil() {
        return enviar(AccionContrato.VER_PERFIL);
    }

    @Override
    public Respuesta recargarSaldo(BigDecimal monto) {
        return enviar(AccionContrato.RECARGAR_SALDO, Parametros.MONTO, monto);
    }

    @Override
    public Respuesta listarCategorias() {
        return enviar(AccionContrato.LISTAR_CATEGORIAS);
    }

    @Override
    public Respuesta listarSubastas(String estado) {
        return enviar(AccionContrato.LISTAR_SUBASTAS, Parametros.ESTADO, estado);
    }

    @Override
    public Respuesta verSubasta(String idSubasta) {
        return enviar(AccionContrato.VER_SUBASTA, Parametros.ID_SUBASTA, idSubasta);
    }

    @Override
    public Respuesta crearSubasta(DatosSubasta datos) {
        return enviar(new Solicitud(AccionContrato.CREAR_SUBASTA, datos.aParametros(), nuevoId()));
    }

    @Override
    public Respuesta cancelarSubasta(String idSubasta) {
        return enviar(AccionContrato.CANCELAR_SUBASTA, Parametros.ID_SUBASTA, idSubasta);
    }

    @Override
    public Respuesta pujar(String idSubasta, BigDecimal monto) {
        return enviar(AccionContrato.PUJAR, Parametros.ID_SUBASTA, idSubasta, Parametros.MONTO, monto);
    }

    @Override
    public Respuesta comprarYa(String idSubasta) {
        return enviar(AccionContrato.COMPRAR_YA, Parametros.ID_SUBASTA, idSubasta);
    }

    @Override
    public Respuesta configurarPujaAutomatica(String idSubasta, BigDecimal montoMaximo) {
        return enviar(AccionContrato.CONFIGURAR_PUJA_AUTOMATICA, Parametros.ID_SUBASTA, idSubasta,
                Parametros.MONTO_MAXIMO, montoMaximo);
    }

    @Override
    public Respuesta pujaMasAlta(String idSubasta) {
        return enviar(AccionContrato.PUJA_MAS_ALTA, Parametros.ID_SUBASTA, idSubasta);
    }

    @Override
    public Respuesta ganador(String idSubasta) {
        return enviar(AccionContrato.GANADOR, Parametros.ID_SUBASTA, idSubasta);
    }

    @Override
    public Respuesta tiempoRestante(String idSubasta) {
        return enviar(AccionContrato.TIEMPO_RESTANTE, Parametros.ID_SUBASTA, idSubasta);
    }

    @Override
    public Respuesta seguirSubasta(String idSubasta) {
        return enviar(AccionContrato.SEGUIR_SUBASTA, Parametros.ID_SUBASTA, idSubasta);
    }

    @Override
    public Respuesta dejarDeSeguir(String idSubasta) {
        return enviar(AccionContrato.DEJAR_DE_SEGUIR, Parametros.ID_SUBASTA, idSubasta);
    }

    @Override
    public Respuesta listarSeguidas() {
        return enviar(AccionContrato.LISTAR_SEGUIDAS);
    }

    @Override
    public Respuesta listarNotificaciones() {
        return enviar(AccionContrato.LISTAR_NOTIFICACIONES);
    }

    @Override
    public Respuesta marcarNotificacionesLeidas() {
        return enviar(AccionContrato.MARCAR_NOTIFICACIONES_LEIDAS);
    }

    @Override
    public Respuesta pagarSubasta(String idSubasta) {
        return enviar(AccionContrato.PAGAR_SUBASTA, Parametros.ID_SUBASTA, idSubasta);
    }

    @Override
    public Respuesta listarPagos() {
        return enviar(AccionContrato.LISTAR_PAGOS);
    }

    // ------------------------------------------------------------------ Transporte

    /** @param claveValor pares clave, valor, clave, valor... */
    private Respuesta enviar(AccionContrato accion, Object... claveValor) {
        Map<String, Object> parametros = new HashMap<>();
        for (int i = 0; i < claveValor.length; i += 2) {
            parametros.put((String) claveValor[i], claveValor[i + 1]);
        }
        return enviar(new Solicitud(accion, parametros, nuevoId()));
    }

    private Respuesta enviar(Solicitud solicitud) {
        PrintWriter destino;
        synchronized (this) {
            if (!estaConectado()) {
                return Respuesta.error("No hay conexión con el servidor.");
            }
            destino = salida;
        }
        CompletableFuture<Respuesta> futura = new CompletableFuture<>();
        pendientes.put(solicitud.idSolicitud(), futura);
        try {
            synchronized (destino) {
                destino.println(ProtocoloJson.serializar(solicitud));
            }
            return futura.get(ESPERA_SEGUNDOS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            return Respuesta.error("El servidor no respondió a tiempo.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Respuesta.error("Operación interrumpida.");
        } catch (ExecutionException e) {
            return Respuesta.error("Se perdió la conexión con el servidor.");
        } finally {
            pendientes.remove(solicitud.idSolicitud());
        }
    }

    private void leer(BufferedReader entrada) {
        try (entrada) {
            String linea;
            while ((linea = entrada.readLine()) != null) {
                procesar(linea);
            }
        } catch (IOException ignorada) {
            // conexión cerrada
        } finally {
            close();
            pendientes.values().forEach(f -> f.completeExceptionally(new IOException("desconectado")));
            oyenteConexion.accept(false);
        }
    }

    private void procesar(String linea) {
        MensajeProtocolo mensaje;
        try {
            mensaje = ProtocoloJson.deserializarMensaje(linea);
        } catch (IllegalArgumentException e) {
            return;   // línea corrupta: se ignora
        }
        if (mensaje instanceof EventoServidor evento) {
            oyenteEventos.accept(evento);
        } else if (mensaje instanceof Respuesta respuesta && respuesta.idSolicitud() != null) {
            CompletableFuture<Respuesta> futura = pendientes.get(respuesta.idSolicitud());
            if (futura != null) {
                futura.complete(respuesta);
            }
        }
    }

    private static String nuevoId() {
        return UUID.randomUUID().toString();
    }
}
