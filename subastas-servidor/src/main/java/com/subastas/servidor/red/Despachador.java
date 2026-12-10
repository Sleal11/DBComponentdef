package com.subastas.servidor.red;

import com.fasterxml.jackson.databind.JsonNode;
import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.ServicioSubastas;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.mensajes.CodecProtocolo;
import com.subastas.protocolo.mensajes.ErrorMensaje;
import com.subastas.protocolo.mensajes.Mensaje;
import com.subastas.protocolo.mensajes.Operacion;
import com.subastas.protocolo.mensajes.Peticiones;
import com.subastas.protocolo.modelo.NuevaSubasta;

import java.util.Objects;

/**
 * Traduce cada petición del protocolo en una llamada al contrato {@link ServicioSubastas} y su
 * resultado (o su error) en la respuesta. No sabe nada de sockets ni de bases de datos.
 */
public final class Despachador {

    private final CodecProtocolo codec;

    /**
     * @param codec codificador de mensajes
     */
    public Despachador(CodecProtocolo codec) {
        this.codec = Objects.requireNonNull(codec, "codec");
    }

    /**
     * @param servicio sesión del cliente
     * @param peticion petición recibida
     * @return la respuesta (nunca lanza excepciones: los errores van dentro de la respuesta)
     */
    public Mensaje atender(ServicioSubastas servicio, Mensaje peticion) {
        long id = peticion.id() == null ? 0 : peticion.id();
        try {
            return Mensaje.exito(id, codec.aDatos(ejecutar(servicio, operacion(peticion.op()), peticion.datos())));
        } catch (SubastaException e) {
            return Mensaje.fallo(id, new ErrorMensaje(e.getCodigo(), e.getMessage()));
        } catch (RuntimeException e) {
            return Mensaje.fallo(id, new ErrorMensaje(CodigoError.ERROR_SERVIDOR, "Error interno del servidor: " + e));
        }
    }

    private Object ejecutar(ServicioSubastas s, Operacion op, JsonNode datos) {
        return switch (op) {
            case INICIAR_SESION -> s.iniciarSesion(codec.leer(datos, Peticiones.Sesion.class).nombre());
            case LISTAR_SUBASTAS -> s.listarSubastas();
            case VER_SUBASTA -> s.verSubasta(subasta(datos));
            case CREAR_SUBASTA -> s.crearSubasta(codec.leer(datos, NuevaSubasta.class));
            case PUJAR -> {
                Peticiones.Pujar p = codec.leer(datos, Peticiones.Pujar.class);
                yield s.pujar(p.subastaId(), p.monto());
            }
            case MONTO_MAS_ALTO -> s.consultarMontoMasAlto(subasta(datos));
            case GANADOR -> s.consultarGanador(subasta(datos));
            case CIERRE -> s.consultarCierre(subasta(datos));
            case CERRAR_SESION -> {
                s.cerrarSesion();
                yield null;
            }
        };
    }

    private long subasta(JsonNode datos) {
        return codec.leer(datos, Peticiones.Subasta.class).subastaId();
    }

    private static Operacion operacion(String op) {
        try {
            return Operacion.valueOf(op);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new SubastaException(CodigoError.DATOS_INVALIDOS, "Operación desconocida: " + op);
        }
    }
}
