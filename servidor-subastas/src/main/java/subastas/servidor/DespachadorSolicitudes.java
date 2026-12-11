package subastas.servidor;

import java.util.Map;

import subastas.contrato.DatosSubasta;
import subastas.contrato.Parametros;
import subastas.contrato.Respuesta;
import subastas.contrato.ServicioSubastas;
import subastas.contrato.Solicitud;

/**
 * Traduce una {@link Solicitud} recibida por el socket en la llamada correspondiente del
 * contrato {@link ServicioSubastas}. Es el espejo exacto de {@code ClienteSocketSubastas}.
 */
final class DespachadorSolicitudes {

    private DespachadorSolicitudes() {
    }

    static Respuesta despachar(Solicitud solicitud, ServicioSubastas servicio) {
        Map<String, Object> p = solicitud.parametros();
        Respuesta respuesta;
        try {
            respuesta = switch (solicitud.accion()) {
                case REGISTRAR_USUARIO -> servicio.registrarUsuario(
                        Parametros.textoOpcional(p, Parametros.USUARIO), Parametros.textoOpcional(p, Parametros.CORREO),
                        (String) p.get(Parametros.CLAVE), Parametros.textoOpcional(p, Parametros.NOMBRE_COMPLETO));
                case INICIAR_SESION -> servicio.iniciarSesion(
                        Parametros.textoOpcional(p, Parametros.USUARIO), (String) p.get(Parametros.CLAVE));
                case CERRAR_SESION -> servicio.cerrarSesion();
                case VER_PERFIL -> servicio.verPerfil();
                case RECARGAR_SALDO -> servicio.recargarSaldo(Parametros.decimal(p, Parametros.MONTO));
                case LISTAR_CATEGORIAS -> servicio.listarCategorias();
                case LISTAR_SUBASTAS -> servicio.listarSubastas(Parametros.textoOpcional(p, Parametros.ESTADO));
                case VER_SUBASTA -> servicio.verSubasta(idSubasta(p));
                case CREAR_SUBASTA -> servicio.crearSubasta(DatosSubasta.desdeParametros(p));
                case CANCELAR_SUBASTA -> servicio.cancelarSubasta(idSubasta(p));
                case PUJAR -> servicio.pujar(idSubasta(p), Parametros.decimal(p, Parametros.MONTO));
                case COMPRAR_YA -> servicio.comprarYa(idSubasta(p));
                case CONFIGURAR_PUJA_AUTOMATICA -> servicio.configurarPujaAutomatica(
                        idSubasta(p), Parametros.decimal(p, Parametros.MONTO_MAXIMO));
                case PUJA_MAS_ALTA -> servicio.pujaMasAlta(idSubasta(p));
                case GANADOR -> servicio.ganador(idSubasta(p));
                case TIEMPO_RESTANTE -> servicio.tiempoRestante(idSubasta(p));
                case SEGUIR_SUBASTA -> servicio.seguirSubasta(idSubasta(p));
                case DEJAR_DE_SEGUIR -> servicio.dejarDeSeguir(idSubasta(p));
                case LISTAR_SEGUIDAS -> servicio.listarSeguidas();
                case LISTAR_NOTIFICACIONES -> servicio.listarNotificaciones();
                case MARCAR_NOTIFICACIONES_LEIDAS -> servicio.marcarNotificacionesLeidas();
                case PAGAR_SUBASTA -> servicio.pagarSubasta(idSubasta(p));
                case LISTAR_PAGOS -> servicio.listarPagos();
            };
        } catch (IllegalArgumentException e) {
            respuesta = Respuesta.error(e.getMessage());
        }
        return respuesta.conIdSolicitud(solicitud.idSolicitud());
    }

    private static String idSubasta(Map<String, Object> p) {
        return Parametros.texto(p, Parametros.ID_SUBASTA);
    }
}
