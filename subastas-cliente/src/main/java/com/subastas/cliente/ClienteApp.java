package com.subastas.cliente;

import com.subastas.cliente.red.ClienteSubastas;
import com.subastas.cliente.simulacion.SimuladorPostores;
import com.subastas.cliente.ui.VentanaCliente;
import com.subastas.protocolo.Protocolo;
import com.subastas.protocolo.SubastaException;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

/**
 * Punto de entrada del cliente de subastas.
 *
 * <pre>
 *   java -jar subastas-cliente.jar [--host H] [--puerto N] [--usuario U]   → ventana
 *   java -jar subastas-cliente.jar --simular 5 [--host H] [--puerto N] [--segundos S]
 *        → sin ventana: 5 postores automáticos pujando durante S segundos (por defecto, hasta Ctrl+C)
 * </pre>
 */
public final class ClienteApp {

    private ClienteApp() {
    }

    /**
     * @param args argumentos de la línea de comandos
     */
    public static void main(String[] args) {
        Map<String, String> op;
        try {
            op = opciones(args);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            System.exit(2);
            return;
        }
        String host = op.getOrDefault("--host", "localhost");
        int puerto = Integer.parseInt(op.getOrDefault("--puerto", String.valueOf(Protocolo.PUERTO_POR_DEFECTO)));
        if (op.containsKey("--simular")) {
            System.exit(simular(host, puerto, Integer.parseInt(op.get("--simular")),
                    Long.parseLong(op.getOrDefault("--segundos", "0"))));
        }
        SwingUtilities.invokeLater(() -> {
            usarNimbus();
            VentanaCliente v = new VentanaCliente();
            v.prellenar(host, puerto, op.get("--usuario"));
            v.setVisible(true);
        });
    }

    private static int simular(String host, int puerto, int cantidad, long segundos) {
        SimuladorPostores simulador = new SimuladorPostores(() -> ClienteSubastas.conectar(host, puerto), cantidad,
                1500, ClienteApp::log);
        try {
            simulador.iniciar();
        } catch (SubastaException | IllegalArgumentException e) {
            System.err.println("No se pudo iniciar la simulación: " + e.getMessage());
            return 1;
        }
        Runtime.getRuntime().addShutdownHook(new Thread(simulador::detener));
        try {
            Thread.sleep(segundos > 0 ? segundos * 1000 : Long.MAX_VALUE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        simulador.detener();
        return 0;
    }

    /**
     * @param args argumentos ({@code --nombre valor})
     * @return mapa opción → valor
     */
    static Map<String, String> opciones(String[] args) {
        Map<String, String> op = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            if (!args[i].startsWith("--") || i + 1 >= args.length) {
                throw new IllegalArgumentException("Uso: [--host H] [--puerto N] [--usuario U] | --simular N "
                        + "[--host H] [--puerto N] [--segundos S]");
            }
            op.put(args[i], args[++i]);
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
