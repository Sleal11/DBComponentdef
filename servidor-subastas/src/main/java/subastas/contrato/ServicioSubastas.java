package subastas.contrato;

import java.math.BigDecimal;

/**
 * Contrato de la plataforma de subastas: TODO lo que un cliente puede hacer.
 *
 * <p>Lo implementan dos clases que nunca se conocen entre sí:</p>
 * <ul>
 *   <li>{@code subastas.servidor.SesionCliente}: la implementación real, que aplica las reglas y
 *       guarda los datos en PostgreSQL usando DBComponent;</li>
 *   <li>{@code subastas.cliente.ClienteSocketSubastas}: un intermediario que convierte cada
 *       llamada en una {@link Solicitud} JSON, la envía por el socket y espera la
 *       {@link Respuesta}.</li>
 * </ul>
 *
 * <p>El usuario que actúa es el que inició sesión en esa conexión: por eso ningún método recibe
 * el identificador del usuario (un cliente no puede pujar en nombre de otro).</p>
 */
public interface ServicioSubastas {

    // ------------------------------------------------------------------ Usuarios

    Respuesta registrarUsuario(String usuario, String correo, String clave, String nombreCompleto);

    Respuesta iniciarSesion(String usuario, String clave);

    Respuesta cerrarSesion();

    Respuesta verPerfil();

    Respuesta recargarSaldo(BigDecimal monto);

    // ------------------------------------------------------------------ Catálogo y subastas

    Respuesta listarCategorias();

    /** @param estado estado de la tabla {@code auctions} ({@code active}, {@code completed}...) o {@code null} para todas */
    Respuesta listarSubastas(String estado);

    Respuesta verSubasta(String idSubasta);

    Respuesta crearSubasta(DatosSubasta datos);

    Respuesta cancelarSubasta(String idSubasta);

    // ------------------------------------------------------------------ Pujas

    Respuesta pujar(String idSubasta, BigDecimal monto);

    Respuesta comprarYa(String idSubasta);

    Respuesta configurarPujaAutomatica(String idSubasta, BigDecimal montoMaximo);

    Respuesta pujaMasAlta(String idSubasta);

    Respuesta ganador(String idSubasta);

    Respuesta tiempoRestante(String idSubasta);

    // ------------------------------------------------------------------ Seguimiento

    Respuesta seguirSubasta(String idSubasta);

    Respuesta dejarDeSeguir(String idSubasta);

    Respuesta listarSeguidas();

    // ------------------------------------------------------------------ Notificaciones

    Respuesta listarNotificaciones();

    Respuesta marcarNotificacionesLeidas();

    // ------------------------------------------------------------------ Pagos

    Respuesta pagarSubasta(String idSubasta);

    Respuesta listarPagos();
}
