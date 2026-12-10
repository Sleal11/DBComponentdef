package com.subastas.servidor.red;

import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.mensajes.CanalMensajes;
import com.subastas.protocolo.mensajes.CodecProtocolo;
import com.subastas.protocolo.mensajes.ErrorMensaje;
import com.subastas.protocolo.mensajes.Mensaje;
import com.subastas.protocolo.mensajes.Operacion;
import com.subastas.protocolo.modelo.Usuario;
import com.subastas.servidor.negocio.MotorSubastas;
import com.subastas.servidor.negocio.SesionSubastas;

import java.io.IOException;

/**
 * Atiende a un cliente conectado: lee sus peticiones una a una, las responde y le reenvía los
 * eventos. Se ejecuta en su propio hilo.
 */
final class ConexionCliente implements Runnable {

    private final CanalMensajes canal;
    private final SesionSubastas sesion;
    private final Despachador despachador;
    private final CodecProtocolo codec;
    private final MonitorServidor monitor;
    private final Runnable alTerminar;
    private final String direccion;

    ConexionCliente(CanalMensajes canal, MotorSubastas motor, CodecProtocolo codec, MonitorServidor monitor,
                    Runnable alTerminar) {
        this.canal = canal;
        this.sesion = new SesionSubastas(motor);
        this.codec = codec;
        this.despachador = new Despachador(codec);
        this.monitor = monitor;
        this.alTerminar = alTerminar;
        this.direccion = canal.direccionRemota();
    }

    String direccion() {
        return direccion;
    }

    /** @return el usuario identificado, o {@code null} */
    Usuario usuario() {
        return sesion.getUsuario();
    }

    @Override
    public void run() {
        monitor.clienteConectado(direccion);
        try {
            String linea;
            while ((linea = canal.recibirLinea()) != null) {
                if (linea.isBlank()) {
                    continue;
                }
                monitor.mensaje(direccion, true, linea);
                Mensaje respuesta = responder(linea);
                enviar(respuesta);
                if (respuesta.ok() && Operacion.CERRAR_SESION.name().equals(opDe(linea))) {
                    break;
                }
            }
        } catch (IOException e) {
            monitor.registro("Conexión " + direccion + " interrumpida: " + e.getMessage());
        } finally {
            sesion.cerrarSesion();
            canal.close();
            monitor.clienteDesconectado(direccion);
            alTerminar.run();
        }
    }

    private Mensaje responder(String linea) {
        Mensaje peticion;
        try {
            peticion = codec.decodificar(linea);
        } catch (SubastaException e) {
            return Mensaje.fallo(null, new ErrorMensaje(e.getCodigo(), e.getMessage()));
        }
        if (!peticion.esPeticion()) {
            return Mensaje.fallo(peticion.id(), new ErrorMensaje(CodigoError.DATOS_INVALIDOS,
                    "El servidor solo acepta peticiones."));
        }
        Usuario antes = sesion.getUsuario();
        Mensaje respuesta = despachador.atender(sesion, peticion);
        Usuario despues = sesion.getUsuario();
        if (despues != null && !despues.equals(antes)) {
            monitor.clienteIdentificado(direccion, despues.nombre());
        }
        return respuesta;
    }

    private String opDe(String linea) {
        try {
            return codec.decodificar(linea).op();
        } catch (SubastaException e) {
            return null;
        }
    }

    /**
     * Envía un mensaje a este cliente. Seguro desde varios hilos.
     *
     * @param mensaje respuesta o evento
     * @throws IOException si la conexión se cerró
     */
    void enviar(Mensaje mensaje) throws IOException {
        String linea = canal.enviar(mensaje);
        if (!mensaje.esEvento()) {
            monitor.mensaje(direccion, false, linea);
        }
    }

    void cerrar() {
        canal.close();
    }
}
