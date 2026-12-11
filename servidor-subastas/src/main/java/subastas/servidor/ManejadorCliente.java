package subastas.servidor;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import subastas.contrato.ProtocoloJson;
import subastas.contrato.Respuesta;
import subastas.contrato.Solicitud;

/**
 * Atiende a UN cliente conectado (corre en un hilo del pool del servidor): lee una línea JSON,
 * la despacha al contrato y responde con otra línea JSON, hasta que el cliente se desconecta.
 */
final class ManejadorCliente implements Runnable {

    private final Socket socket;
    private final ManejadorContratoBD manejador;
    private final BusEventos bus;
    private final Consumer<String> registro;

    ManejadorCliente(Socket socket, ManejadorContratoBD manejador, BusEventos bus, Consumer<String> registro) {
        this.socket = socket;
        this.manejador = manejador;
        this.bus = bus;
        this.registro = registro;
    }

    @Override
    public void run() {
        String remoto = socket.getRemoteSocketAddress().toString();
        BusEventos.Canal canal = null;
        try (socket;
                BufferedReader entrada = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                PrintWriter salida = new PrintWriter(
                        new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true)) {
            canal = bus.registrar(salida);
            SesionCliente sesion = new SesionCliente(manejador, canal::asignarUsuario);
            registro.accept("Cliente conectado: " + remoto);
            String linea;
            while ((linea = entrada.readLine()) != null) {
                if (!linea.isBlank()) {
                    canal.enviar(atender(linea, sesion));
                }
            }
        } catch (IOException e) {
            registro.accept("Conexión con " + remoto + " interrumpida: " + e.getMessage());
        } finally {
            if (canal != null) {
                bus.retirar(canal);
            }
            registro.accept("Cliente desconectado: " + remoto);
        }
    }

    private Respuesta atender(String linea, SesionCliente sesion) {
        Solicitud solicitud;
        try {
            solicitud = ProtocoloJson.deserializarSolicitud(linea);
        } catch (IllegalArgumentException e) {
            return Respuesta.error(e.getMessage());
        }
        try {
            return DespachadorSolicitudes.despachar(solicitud, sesion);
        } catch (RuntimeException e) {
            registro.accept("Error inesperado en " + solicitud.accion() + ": " + e);
            return Respuesta.error("Error interno del servidor.").conIdSolicitud(solicitud.idSolicitud());
        }
    }
}
