package subastas.servidor;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import subastas.contrato.DatosSubasta;
import subastas.contrato.Respuesta;
import subastas.contrato.ServicioSubastas;

/**
 * Implementación del contrato {@link ServicioSubastas} del lado del servidor, una por conexión.
 *
 * <p>Recuerda qué usuario inició sesión en esta conexión y se lo pasa a
 * {@link ManejadorContratoBD}. Así el cliente nunca envía su propio id: no puede hacerse pasar
 * por otro.</p>
 */
public class SesionCliente implements ServicioSubastas {

    private final ManejadorContratoBD manejador;
    private final Consumer<UUID> alCambiarUsuario;
    private volatile UUID usuario;

    /**
     * @param alCambiarUsuario se avisa al iniciar/cerrar sesión (el bus de eventos lo usa para
     *                         enviar notificaciones personales a esta conexión)
     */
    public SesionCliente(ManejadorContratoBD manejador, Consumer<UUID> alCambiarUsuario) {
        this.manejador = manejador;
        this.alCambiarUsuario = alCambiarUsuario;
    }

    /** @return el usuario de la sesión o {@code null} */
    public UUID usuario() {
        return usuario;
    }

    @Override
    public Respuesta registrarUsuario(String usuario, String correo, String clave, String nombreCompleto) {
        return manejador.registrarUsuario(usuario, correo, clave, nombreCompleto);
    }

    @Override
    public Respuesta iniciarSesion(String nombreUsuario, String clave) {
        Respuesta respuesta = manejador.iniciarSesion(nombreUsuario, clave);
        if (respuesta.ok()) {
            usuario = UUID.fromString(respuesta.primeraFila().get("id").toString());
            alCambiarUsuario.accept(usuario);
        }
        return respuesta;
    }

    @Override
    public Respuesta cerrarSesion() {
        return conSesion(id -> {
            usuario = null;
            alCambiarUsuario.accept(null);
            return Respuesta.exito("Sesión cerrada.");
        });
    }

    @Override
    public Respuesta verPerfil() {
        return conSesion(manejador::verPerfil);
    }

    @Override
    public Respuesta recargarSaldo(BigDecimal monto) {
        return conSesion(id -> manejador.recargarSaldo(id, monto));
    }

    @Override
    public Respuesta listarCategorias() {
        return manejador.listarCategorias();
    }

    @Override
    public Respuesta listarSubastas(String estado) {
        return manejador.listarSubastas(estado);
    }

    @Override
    public Respuesta verSubasta(String idSubasta) {
        return manejador.verSubasta(idSubasta, usuario);
    }

    @Override
    public Respuesta crearSubasta(DatosSubasta datos) {
        return conSesion(id -> manejador.crearSubasta(id, datos));
    }

    @Override
    public Respuesta cancelarSubasta(String idSubasta) {
        return conSesion(id -> manejador.cancelarSubasta(id, idSubasta));
    }

    @Override
    public Respuesta pujar(String idSubasta, BigDecimal monto) {
        return conSesion(id -> manejador.pujar(id, idSubasta, monto));
    }

    @Override
    public Respuesta comprarYa(String idSubasta) {
        return conSesion(id -> manejador.comprarYa(id, idSubasta));
    }

    @Override
    public Respuesta configurarPujaAutomatica(String idSubasta, BigDecimal montoMaximo) {
        return conSesion(id -> manejador.configurarPujaAutomatica(id, idSubasta, montoMaximo));
    }

    @Override
    public Respuesta pujaMasAlta(String idSubasta) {
        return manejador.pujaMasAlta(idSubasta);
    }

    @Override
    public Respuesta ganador(String idSubasta) {
        return manejador.ganador(idSubasta);
    }

    @Override
    public Respuesta tiempoRestante(String idSubasta) {
        return manejador.tiempoRestante(idSubasta);
    }

    @Override
    public Respuesta seguirSubasta(String idSubasta) {
        return conSesion(id -> manejador.seguirSubasta(id, idSubasta));
    }

    @Override
    public Respuesta dejarDeSeguir(String idSubasta) {
        return conSesion(id -> manejador.dejarDeSeguir(id, idSubasta));
    }

    @Override
    public Respuesta listarSeguidas() {
        return conSesion(manejador::listarSeguidas);
    }

    @Override
    public Respuesta listarNotificaciones() {
        return conSesion(manejador::listarNotificaciones);
    }

    @Override
    public Respuesta marcarNotificacionesLeidas() {
        return conSesion(manejador::marcarNotificacionesLeidas);
    }

    @Override
    public Respuesta pagarSubasta(String idSubasta) {
        return conSesion(id -> manejador.pagarSubasta(id, idSubasta));
    }

    @Override
    public Respuesta listarPagos() {
        return conSesion(manejador::listarPagos);
    }

    private Respuesta conSesion(Function<UUID, Respuesta> accion) {
        UUID actual = usuario;
        if (actual == null) {
            return Respuesta.error("Debes iniciar sesión para realizar esta operación.");
        }
        return accion.apply(actual);
    }
}
