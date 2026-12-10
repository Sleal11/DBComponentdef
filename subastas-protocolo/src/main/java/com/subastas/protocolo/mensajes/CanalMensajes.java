package com.subastas.protocolo.mensajes;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Envía y recibe mensajes por un socket: una línea JSON en UTF-8 por mensaje. Lo usan el cliente y
 * el servidor. Enviar es seguro desde varios hilos; recibir debe hacerlo un único hilo.
 */
public final class CanalMensajes implements Closeable {

    /** Longitud máxima de una línea: evita que un cliente agote la memoria del servidor. */
    public static final int MAX_BYTES_LINEA = 256 * 1024;

    private final Socket socket;
    private final InputStream entrada;
    private final OutputStream salida;
    private final CodecProtocolo codec;

    /**
     * @param socket socket ya conectado
     * @param codec  codificador de mensajes
     * @throws IOException si no se pueden abrir los flujos del socket
     */
    public CanalMensajes(Socket socket, CodecProtocolo codec) throws IOException {
        this.socket = socket;
        this.entrada = new BufferedInputStream(socket.getInputStream());
        this.salida = socket.getOutputStream();
        this.codec = codec;
    }

    /**
     * @param mensaje mensaje a enviar
     * @return la línea enviada (para mostrar el tráfico)
     * @throws IOException si el socket está cerrado
     */
    public String enviar(Mensaje mensaje) throws IOException {
        String linea = codec.codificar(mensaje);
        byte[] bytes = (linea + "\n").getBytes(StandardCharsets.UTF_8);
        synchronized (salida) {
            salida.write(bytes);
            salida.flush();
        }
        return linea;
    }

    /**
     * Espera la siguiente línea.
     *
     * @return la línea recibida (sin el salto de línea), o {@code null} si el otro extremo cerró la conexión
     * @throws IOException si la línea supera {@link #MAX_BYTES_LINEA} o falla la lectura
     */
    public String recibirLinea() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(256);
        while (true) {
            int b = entrada.read();
            if (b == -1) {
                return buffer.size() == 0 ? null : buffer.toString(StandardCharsets.UTF_8);
            }
            if (b == '\n') {
                String linea = buffer.toString(StandardCharsets.UTF_8);
                return linea.endsWith("\r") ? linea.substring(0, linea.length() - 1) : linea;
            }
            if (buffer.size() >= MAX_BYTES_LINEA) {
                throw new IOException("Mensaje demasiado largo (más de " + MAX_BYTES_LINEA + " bytes).");
            }
            buffer.write(b);
        }
    }

    /**
     * @return dirección del otro extremo, como {@code 127.0.0.1:53122}
     */
    public String direccionRemota() {
        return socket.getInetAddress().getHostAddress() + ":" + socket.getPort();
    }

    /** Cierra el socket. Llamarlo dos veces no tiene efecto. */
    @Override
    public void close() {
        try {
            socket.close();
        } catch (IOException e) {
            // Ya estaba cerrado o roto: nada más que hacer.
        }
    }
}
