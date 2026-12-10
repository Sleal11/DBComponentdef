package com.subastas.servidor.ui;

import com.dbcomponent.api.ConnectionConfig;
import com.subastas.protocolo.Dinero;
import com.subastas.protocolo.Protocolo;
import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.servidor.Arranque;
import com.subastas.servidor.ServidorEnMarcha;
import com.subastas.servidor.negocio.OyenteMotor;
import com.subastas.servidor.red.MonitorServidor;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Ventana del servidor: elegir la base de datos y el puerto, iniciar o detener el servidor, y ver
 * en vivo las subastas, los clientes conectados, el tráfico JSON y el registro de sucesos.
 *
 * <p>El trabajo lento (conectar, consultar) se hace fuera del hilo de Swing; lo que llega de los
 * hilos de red se pasa a Swing con {@link SwingUtilities#invokeLater}.</p>
 */
public final class VentanaServidor extends JFrame {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final int MAX_CARACTERES_TEXTO = 200_000;

    private final JComboBox<String> gestor = new JComboBox<>(new String[]{"SQLite", "PostgreSQL"});
    private final JTextField archivo = new JTextField("subastas.db", 22);
    private final JTextField host = new JTextField("localhost", 10);
    private final JTextField puertoBd = new JTextField("5432", 5);
    private final JTextField base = new JTextField("subastas", 10);
    private final JTextField usuario = new JTextField("postgres", 9);
    private final JPasswordField clave = new JPasswordField(9);
    private final JSpinner puerto = new JSpinner(new SpinnerNumberModel(Protocolo.PUERTO_POR_DEFECTO, 1, 65535, 1));
    private final JButton iniciar = new JButton("Iniciar servidor");
    private final JButton detener = new JButton("Detener");
    private final JLabel estado = new JLabel("Servidor detenido.");

    private final ModeloSubastas subastas = new ModeloSubastas();
    private final DefaultTableModel clientes = new DefaultTableModel(new String[]{"Conexión", "Usuario"}, 0) {
        @Override
        public boolean isCellEditable(int fila, int columna) {
            return false;
        }
    };
    private final Map<String, String> usuariosPorConexion = new LinkedHashMap<>();
    private final JTextArea trafico = areaTexto();
    private final JTextArea registro = areaTexto();

    /** Consultas a la base fuera del hilo de Swing, de una en una. */
    private final ExecutorService fondo = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ventana-servidor");
        t.setDaemon(true);
        return t;
    });
    private final OyenteMotor oyente = (tipo, subasta) -> alCambiar(tipo, subasta);
    private ServidorEnMarcha enMarcha;

    /** Crea la ventana (llamar desde el hilo de Swing). */
    public VentanaServidor() {
        super("Simulacro de subastas — Servidor");
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                salir();
            }
        });

        JPanel arriba = new JPanel(new BorderLayout());
        arriba.add(panelConfiguracion(), BorderLayout.CENTER);
        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        botones.add(iniciar);
        botones.add(detener);
        arriba.add(botones, BorderLayout.SOUTH);

        JTabbedPane pestanas = new JTabbedPane();
        JTable tablaSubastas = new JTable(subastas);
        tablaSubastas.setAutoCreateRowSorter(true);
        int[] anchos = {35, 200, 80, 95, 95, 50, 85, 105, 70, 170};
        for (int i = 0; i < anchos.length; i++) {
            tablaSubastas.getColumnModel().getColumn(i).setPreferredWidth(anchos[i]);
        }
        tablaSubastas.setFillsViewportHeight(true);
        pestanas.addTab("Subastas", new JScrollPane(tablaSubastas));
        JTable tablaClientes = new JTable(clientes);
        tablaClientes.setFillsViewportHeight(true);
        pestanas.addTab("Clientes conectados", new JScrollPane(tablaClientes));
        pestanas.addTab("Tráfico (JSON)", new JScrollPane(trafico));
        pestanas.addTab("Registro", new JScrollPane(registro));

        estado.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        JPanel raiz = new JPanel(new BorderLayout(0, 6));
        raiz.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        raiz.add(arriba, BorderLayout.NORTH);
        raiz.add(pestanas, BorderLayout.CENTER);
        setContentPane(raiz);
        add(estado, BorderLayout.SOUTH);

        iniciar.addActionListener(e -> iniciar());
        detener.addActionListener(e -> detener());
        actualizarBotones(false);

        // Refresca la columna "Cierra en" cada segundo sin consultar la base.
        new Timer(1000, e -> subastas.refrescarTiempos()).start();

        puerto.setEditor(new JSpinner.NumberEditor(puerto, "#"));   // 5050, no "5,050"

        setPreferredSize(new Dimension(1100, 640));
        pack();
        setLocationRelativeTo(null);
    }

    // ------------------------------------------------------------------ configuración

    private JPanel panelConfiguracion() {
        JPanel sqlite = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        sqlite.add(new JLabel("Archivo:"));
        sqlite.add(archivo);
        JButton examinar = new JButton("Examinar…");
        examinar.addActionListener(e -> {
            JFileChooser selector = new JFileChooser(new File(archivo.getText()).getAbsoluteFile().getParentFile());
            if (selector.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                archivo.setText(selector.getSelectedFile().getPath());
            }
        });
        sqlite.add(examinar);

        JPanel postgres = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        postgres.add(new JLabel("Host:"));
        postgres.add(host);
        postgres.add(new JLabel("Puerto:"));
        postgres.add(puertoBd);
        postgres.add(new JLabel("Base:"));
        postgres.add(base);
        postgres.add(new JLabel("Usuario:"));
        postgres.add(usuario);
        postgres.add(new JLabel("Clave:"));
        postgres.add(clave);

        CardLayout tarjetas = new CardLayout();
        JPanel datos = new JPanel(tarjetas);
        datos.add(sqlite, "SQLite");
        datos.add(postgres, "PostgreSQL");
        gestor.addActionListener(e -> tarjetas.show(datos, (String) gestor.getSelectedItem()));

        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBorder(BorderFactory.createTitledBorder("Base de datos (DBComponent) y red"));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 4, 3, 4);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;
        c.gridy = 0;
        panel.add(new JLabel("Gestor:"), c);
        c.gridx = 1;
        panel.add(gestor, c);
        c.gridx = 2;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(datos, c);
        c.gridx = 0;
        c.gridy = 1;
        c.weightx = 0;
        c.fill = GridBagConstraints.NONE;
        panel.add(new JLabel("Puerto TCP:"), c);
        c.gridx = 1;
        panel.add(puerto, c);
        return panel;
    }

    private ConnectionConfig configuracion() {
        if ("SQLite".equals(gestor.getSelectedItem())) {
            return ConnectionConfig.builder("sqlite").database(archivo.getText().strip()).build();
        }
        return ConnectionConfig.builder("postgresql")
                .host(host.getText().strip())
                .port(Integer.parseInt(puertoBd.getText().strip()))
                .database(base.getText().strip())
                .username(usuario.getText().strip())
                .password(new String(clave.getPassword()))
                .build();
    }

    // ------------------------------------------------------------------ iniciar / detener

    private void iniciar() {
        ConnectionConfig config;
        try {
            config = configuracion();
        } catch (RuntimeException e) {
            mostrarEstado("Configuración no válida: " + e.getMessage());
            return;
        }
        int numeroPuerto = (Integer) puerto.getValue();
        iniciar.setEnabled(false);
        mostrarEstado("Conectando…");
        new SwingWorker<ServidorEnMarcha, Void>() {
            @Override
            protected ServidorEnMarcha doInBackground() throws Exception {
                return Arranque.arrancar(config, numeroPuerto, new MonitorVentana(), Clock.systemDefaultZone());
            }

            @Override
            protected void done() {
                try {
                    enMarcha = get();
                    enMarcha.getMotor().agregarOyente(oyente);
                    actualizarBotones(true);
                    mostrarEstado("Escuchando en el puerto " + enMarcha.getPuerto() + " — "
                            + enMarcha.getBaseDeDatos().productName() + " " + enMarcha.getBaseDeDatos().productVersion());
                    recargarSubastas();
                } catch (Exception e) {
                    Throwable causa = e.getCause() == null ? e : e.getCause();
                    actualizarBotones(false);
                    mostrarEstado("No se pudo iniciar: " + causa.getMessage());
                    anotar(registro, "Error al iniciar: " + causa);
                }
            }
        }.execute();
    }

    private void detener() {
        ServidorEnMarcha actual = enMarcha;
        if (actual == null) {
            return;
        }
        enMarcha = null;
        detener.setEnabled(false);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                actual.getMotor().quitarOyente(oyente);
                actual.detener();
                return null;
            }

            @Override
            protected void done() {
                usuariosPorConexion.clear();
                refrescarClientes();
                actualizarBotones(false);
                mostrarEstado("Servidor detenido.");   // el registro ya lo anotó el monitor
            }
        }.execute();
    }

    private void salir() {
        ServidorEnMarcha actual = enMarcha;
        enMarcha = null;
        if (actual != null) {
            actual.detener();
        }
        fondo.shutdownNow();
        dispose();
    }

    private void actualizarBotones(boolean funcionando) {
        iniciar.setEnabled(!funcionando);
        detener.setEnabled(funcionando);
        for (var campo : List.of(gestor, archivo, host, puertoBd, base, usuario, clave, puerto)) {
            campo.setEnabled(!funcionando);
        }
    }

    // ------------------------------------------------------------------ sucesos

    private void alCambiar(TipoEvento tipo, ResumenSubasta s) {
        SwingUtilities.invokeLater(() -> {
            subastas.actualizar(s);
            // El cierre ya lo anota el cierre automático en el registro; aquí solo lo demás.
            switch (tipo) {
                case SUBASTA_CREADA -> anotar(registro, s.vendedor() + " publicó la subasta #" + s.id() + " «"
                        + s.titulo() + "»");
                case NUEVA_PUJA -> anotar(registro, s.mejorPostor() + " pujó " + Dinero.formatear(s.montoActual())
                        + " en #" + s.id());
                case SUBASTA_CERRADA -> { }
            }
        });
    }

    private void recargarSubastas() {
        ServidorEnMarcha actual = enMarcha;
        if (actual == null) {
            return;
        }
        fondo.execute(() -> {
            try {
                List<ResumenSubasta> lista = actual.getMotor().listar();
                SwingUtilities.invokeLater(() -> subastas.reemplazar(lista));
            } catch (RuntimeException e) {
                SwingUtilities.invokeLater(() -> anotar(registro, "No se pudieron leer las subastas: " + e.getMessage()));
            }
        });
    }

    private void refrescarClientes() {
        clientes.setRowCount(0);
        usuariosPorConexion.forEach((conexion, nombre) -> clientes.addRow(new Object[]{conexion, nombre}));
        if (enMarcha != null) {
            mostrarEstado("Escuchando en el puerto " + enMarcha.getPuerto() + " — " + usuariosPorConexion.size()
                    + " cliente(s) conectado(s)");
        }
    }

    private void mostrarEstado(String texto) {
        estado.setText(texto);
    }

    private static JTextArea areaTexto() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        return area;
    }

    /** Añade una línea con la hora y recorta el principio si el texto crece demasiado. */
    private static void anotar(JTextArea area, String linea) {
        area.append("[" + LocalTime.now().format(HORA) + "] " + linea + "\n");
        int exceso = area.getDocument().getLength() - MAX_CARACTERES_TEXTO;
        if (exceso > 0) {
            area.replaceRange("", 0, exceso);
        }
        area.setCaretPosition(area.getDocument().getLength());
    }

    /** Pasa al hilo de Swing lo que informa el servidor desde sus hilos de red. */
    private final class MonitorVentana implements MonitorServidor {
        @Override
        public void clienteConectado(String conexion) {
            SwingUtilities.invokeLater(() -> {
                usuariosPorConexion.put(conexion, "(sin identificar)");
                refrescarClientes();
                anotar(registro, "Cliente conectado: " + conexion);
            });
        }

        @Override
        public void clienteIdentificado(String conexion, String nombre) {
            SwingUtilities.invokeLater(() -> {
                usuariosPorConexion.put(conexion, nombre);
                refrescarClientes();
                anotar(registro, conexion + " inició sesión como " + nombre);
            });
        }

        @Override
        public void clienteDesconectado(String conexion) {
            SwingUtilities.invokeLater(() -> {
                usuariosPorConexion.remove(conexion);
                refrescarClientes();
                anotar(registro, "Cliente desconectado: " + conexion);
            });
        }

        @Override
        public void mensaje(String conexion, boolean entrante, String linea) {
            SwingUtilities.invokeLater(() -> anotar(trafico, conexion + (entrante ? "  →  " : "  ←  ") + linea));
        }

        @Override
        public void registro(String texto) {
            SwingUtilities.invokeLater(() -> anotar(registro, texto));
        }
    }

    /** Tabla de subastas: se actualiza fila a fila con cada evento del motor. */
    private static final class ModeloSubastas extends AbstractTableModel {
        private static final String[] COLUMNAS = {"#", "Título", "Vendedor", "Precio inicial", "Puja más alta",
                "Pujas", "Va ganando", "Cierra", "Cierra en", "Estado / ganador"};
        private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss")
                .withZone(ZoneId.systemDefault());
        private final List<ResumenSubasta> filas = new ArrayList<>();

        void reemplazar(List<ResumenSubasta> lista) {
            filas.clear();
            filas.addAll(lista);
            fireTableDataChanged();
        }

        void actualizar(ResumenSubasta s) {
            for (int i = 0; i < filas.size(); i++) {
                if (filas.get(i).id() == s.id()) {
                    filas.set(i, s);
                    fireTableRowsUpdated(i, i);
                    return;
                }
            }
            filas.add(s);
            fireTableRowsInserted(filas.size() - 1, filas.size() - 1);
        }

        void refrescarTiempos() {
            if (!filas.isEmpty()) {
                fireTableRowsUpdated(0, filas.size() - 1);
            }
        }

        @Override
        public int getRowCount() {
            return filas.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNAS.length;
        }

        @Override
        public String getColumnName(int columna) {
            return COLUMNAS[columna];
        }

        @Override
        public Class<?> getColumnClass(int columna) {
            return columna == 0 || columna == 5 ? Long.class : String.class;
        }

        @Override
        public Object getValueAt(int fila, int columna) {
            ResumenSubasta s = filas.get(fila);
            boolean abierta = s.estado() == EstadoSubasta.ABIERTA;
            return switch (columna) {
                case 0 -> s.id();
                case 1 -> s.titulo();
                case 2 -> s.vendedor();
                case 3 -> Dinero.formatear(s.precioInicial());
                case 4 -> s.cantidadPujas() == 0 ? "—" : Dinero.formatear(s.montoActual());
                case 5 -> (long) s.cantidadPujas();
                case 6 -> s.mejorPostor() == null ? "—" : s.mejorPostor();
                case 7 -> FECHA.format(Instant.ofEpochMilli(s.fechaCierre()));
                case 8 -> abierta ? restante(s.fechaCierre() - System.currentTimeMillis()) : "—";
                default -> abierta ? "ABIERTA"
                        : "CERRADA — " + (s.ganador() == null ? "sin ganador" : "ganó " + s.ganador());
            };
        }

        private static String restante(long ms) {
            if (ms <= 0) {
                return "cerrando…";
            }
            long seg = ms / 1000;
            return seg >= 3600 ? String.format("%dh %02dm", seg / 3600, seg % 3600 / 60)
                    : String.format("%02d:%02d", seg / 60, seg % 60);
        }
    }
}
