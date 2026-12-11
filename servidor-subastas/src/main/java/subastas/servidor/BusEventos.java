package subastas.servidor;

import java.io.PrintWriter;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import subastas.contrato.EventoServidor;
import subastas.contrato.MensajeProtocolo;
import subastas.contrato.ProtocoloJson;
import subastas.servidor.reglas.PublicadorEventos;

/**
 * Reparte los eventos en tiempo real entre las conexiones abiertas.
 *
 * <p>Cada conexión es un {@link Canal}: su escritor y el usuario que inició sesión en ella (si
 * lo hay). Escribir en un canal está sincronizado para que una respuesta y un evento nunca se
 * mezclen en la misma línea.</p>
 */
public class BusEventos implements PublicadorEventos {

    /** Una conexión de cliente. */
    public static final class Canal {
        private final PrintWriter salida;
        private volatile UUID usuario;

        Canal(PrintWriter salida) {
            this.salida = Objects.requireNonNull(salida);
        }

        void asignarUsuario(UUID usuario) {
            this.usuario = usuario;
        }

        /** Escribe un mensaje como una línea JSON. */
        public void enviar(MensajeProtocolo mensaje) {
            String linea = ProtocoloJson.serializar(mensaje);
            synchronized (this) {
                salida.println(linea);
                salida.flush();
            }
        }
    }

    private final Map<Canal, Boolean> canales = new ConcurrentHashMap<>();

    public Canal registrar(PrintWriter salida) {
        Canal canal = new Canal(salida);
        canales.put(canal, Boolean.TRUE);
        return canal;
    }

    public void retirar(Canal canal) {
        canales.remove(canal);
    }

    public int conexiones() {
        return canales.size();
    }

    @Override
    public void difundir(EventoServidor evento) {
        canales.keySet().forEach(canal -> canal.enviar(evento));
    }

    @Override
    public void enviarA(UUID usuario, EventoServidor evento) {
        canales.keySet().stream()
                .filter(canal -> usuario.equals(canal.usuario))
                .forEach(canal -> canal.enviar(evento));
    }
}
