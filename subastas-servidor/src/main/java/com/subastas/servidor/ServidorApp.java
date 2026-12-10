package com.subastas.servidor;

import com.dbcomponent.api.ConnectionConfig;
import com.subastas.protocolo.Protocolo;
import com.subastas.servidor.red.MonitorServidor;
import com.subastas.servidor.ui.VentanaServidor;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

/**
 * Punto de entrada del servidor de subastas.
 *
 * <pre>
 *   java -jar subastas-servidor.jar                       → ventana del servidor
 *   java -jar subastas-servidor.jar --consola [opciones]  → sin ventana (registro en consola)
 *
 *   Opciones de --consola:
 *     --puerto N          puerto TCP (por defecto 5050)
 *     --bd sqlite|postgresql
 *     --archivo RUTA      archivo SQLite (por defecto subastas.db)
 *     --host H --puerto-bd N --base B --usuario U --clave C   (PostgreSQL)
 *     --trafico           muestra cada mensaje JSON
 * </pre>
 */
public final class ServidorApp {

    private ServidorApp() {
    }

    /**
     * @param args argumentos de la línea de comandos
     */
    public static void main(String[] args) {
        if (args.length > 0 && "--consola".equals(args[0])) {
            System.exit(consola(args));
        }
        SwingUtilities.invokeLater(() -> {
            usarNimbus();
            new VentanaServidor().setVisible(true);
        });
    }

    private static int consola(String[] args) {
        Map<String, String> op;
        ConnectionConfig config;
        int puerto;
        try {
            op = opciones(args);
            config = configuracion(op);
            puerto = Integer.parseInt(op.getOrDefault("--puerto", String.valueOf(Protocolo.PUERTO_POR_DEFECTO)));
        } catch (RuntimeException e) {
            System.err.println("Opciones no válidas: " + e.getMessage());
            return 2;
        }
        boolean trafico = op.containsKey("--trafico");
        MonitorServidor monitor = new MonitorServidor() {
            @Override
            public void clienteConectado(String conexion) {
                log("Cliente conectado: " + conexion);
            }

            @Override
            public void clienteIdentificado(String conexion, String usuario) {
                log(conexion + " inició sesión como " + usuario);
            }

            @Override
            public void clienteDesconectado(String conexion) {
                log("Cliente desconectado: " + conexion);
            }

            @Override
            public void mensaje(String conexion, boolean entrante, String linea) {
                if (trafico) {
                    log(conexion + (entrante ? " >> " : " << ") + linea);   // ASCII: se ve bien en cualquier consola
                }
            }

            @Override
            public void registro(String texto) {
                log(texto);
            }
        };
        ServidorEnMarcha servidor;
        try {
            servidor = Arranque.arrancar(config, puerto, monitor, Clock.systemDefaultZone());
        } catch (IOException | RuntimeException e) {
            System.err.println("No se pudo iniciar el servidor: " + e.getMessage());
            return 1;
        }
        log("Pulse Ctrl+C para detener el servidor.");
        CountDownLatch fin = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            servidor.detener();   // registra "Servidor detenido." a través del monitor
            fin.countDown();
        }));
        try {
            fin.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return 0;
    }

    /**
     * Construye la configuración de conexión a partir de las opciones de consola.
     *
     * @param op opciones ({@code --bd}, {@code --archivo}, {@code --host}...)
     * @return configuración para DBComponent
     */
    static ConnectionConfig configuracion(Map<String, String> op) {
        String bd = op.getOrDefault("--bd", "sqlite");
        return switch (bd) {
            case "sqlite" -> ConnectionConfig.builder("sqlite").database(op.getOrDefault("--archivo", "subastas.db"))
                    .build();
            case "postgresql" -> ConnectionConfig.builder("postgresql")
                    .host(op.getOrDefault("--host", "localhost"))
                    .port(Integer.parseInt(op.getOrDefault("--puerto-bd", "5432")))
                    .database(op.getOrDefault("--base", "subastas"))
                    .username(op.getOrDefault("--usuario", "postgres"))
                    .password(op.getOrDefault("--clave", ""))
                    .build();
            default -> throw new IllegalArgumentException("--bd debe ser sqlite o postgresql");
        };
    }

    /**
     * @param args argumentos ({@code --nombre valor} o banderas sin valor)
     * @return mapa opción → valor ("" para banderas)
     */
    static Map<String, String> opciones(String[] args) {
        Map<String, String> op = new HashMap<>();
        for (int i = 1; i < args.length; i++) {
            if (!args[i].startsWith("--")) {
                throw new IllegalArgumentException("Opción inesperada: " + args[i]);
            }
            boolean conValor = i + 1 < args.length && !args[i + 1].startsWith("--");
            op.put(args[i], conValor ? args[++i] : "");
        }
        return op;
    }

    private static void log(String texto) {
        System.out.println("[" + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")) + "] " + texto);
    }

    private static void usarNimbus() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    return;
                }
            }
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException e) {
            // Se queda el aspecto por defecto.
        }
    }
}
