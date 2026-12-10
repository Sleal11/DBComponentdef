package com.subastas.cliente.ui;

import com.subastas.cliente.red.ClienteSubastas;
import com.subastas.cliente.simulacion.SimuladorPostores;
import com.subastas.protocolo.Dinero;
import com.subastas.protocolo.EscuchaSubastas;
import com.subastas.protocolo.Protocolo;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.mensajes.TipoEvento;
import com.subastas.protocolo.modelo.DetalleSubasta;
import com.subastas.protocolo.modelo.EstadoCierre;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.OfertaMaxima;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResultadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Ventana del cliente: conectarse a un servidor, ver las subastas en vivo, pujar, publicar una
 * subasta, hacer las tres consultas (monto más alto, ganador y cierre), lanzar postores
 * automáticos y ver el tráfico JSON.
 *
 * <p>Las llamadas al servidor se hacen en un hilo de fondo; los resultados y los eventos se pasan
 * al hilo de Swing con {@link SwingUtilities#invokeLater}.</p>
 */
public final class VentanaCliente extends JFrame {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private static final int MAX_CARACTERES_TEXTO = 200_000;
    private static final Color VERDE = new Color(20, 120, 50);
    private static final Color ROJO = new Color(170, 30, 30);

    // Conexión
    private final JTextField host = new JTextField("localhost", 10);
    private final JTextField puerto = new JTextField(String.valueOf(Protocolo.PUERTO_POR_DEFECTO), 5);
    private final JTextField nombre = new JTextField(10);
    private final JButton conectar = new JButton("Conectar");
    private final JButton desconectar = new JButton("Desconectar");
    private final JButton nueva = new JButton("Publicar subasta…");
    private final JSpinner cantidadPostores = new JSpinner(new SpinnerNumberModel(4, 1, 50, 1));
    private final JButton simular = new JButton("Simular postores");
    private final JLabel estado = new JLabel("Sin conexión.");

    // Lista
    private final ModeloTablaSubastas modelo = new ModeloTablaSubastas(this::horaServidor);
    private final JTable tabla = new JTable(modelo);

    // Detalle
    private final JLabel titulo = etiqueta(18, Font.BOLD);
    private final JLabel vendedor = new JLabel(" ");
    private final JTextArea descripcion = new JTextArea(3, 30);
    private final JLabel precioInicial = new JLabel("—");
    private final JLabel incrementoMinimo = new JLabel("—");
    private final JLabel pujaActual = etiqueta(22, Font.BOLD);
    private final JLabel vaGanando = new JLabel("—");
    private final JLabel cierra = new JLabel("—");
    private final JLabel restante = etiqueta(22, Font.BOLD);
    private final JLabel estadoSubasta = etiqueta(13, Font.BOLD);
    private final DefaultListModel<String> historial = new DefaultListModel<>();
    private final JTextField monto = new JTextField(10);
    private final JButton pujar = new JButton("Pujar");
    private final JButton consultarMonto = new JButton("Monto más alto");
    private final JButton consultarGanador = new JButton("Ganador");
    private final JButton consultarCierre = new JButton("Cierre");
    private final JLabel respuestaConsulta = new JLabel(" ");

    private final JTextArea trafico = areaTexto();
    private final JTextArea actividad = areaTexto();

    private final ExecutorService fondo = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ventana-cliente");
        t.setDaemon(true);
        return t;
    });
    private volatile ClienteSubastas cliente;
    private volatile long desfaseServidor;   // hora del servidor - hora local (ms)
    private DetalleSubasta detalle;
    private SimuladorPostores simulador;

    /** Crea la ventana (llamar desde el hilo de Swing). */
    public VentanaCliente() {
        super("Simulacro de subastas — Cliente");
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                salir();
            }
        });

        JTabbedPane pestanas = new JTabbedPane();
        JSplitPane division = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, panelLista(), panelDetalle());
        division.setResizeWeight(0.6);
        pestanas.addTab("Subastas", division);
        pestanas.addTab("Actividad", new JScrollPane(actividad));
        pestanas.addTab("Tráfico (JSON)", new JScrollPane(trafico));

        JPanel raiz = new JPanel(new BorderLayout(0, 6));
        raiz.setBorder(BorderFactory.createEmptyBorder(8, 8, 4, 8));
        raiz.add(panelConexion(), BorderLayout.NORTH);
        raiz.add(pestanas, BorderLayout.CENTER);
        raiz.add(estado, BorderLayout.SOUTH);
        setContentPane(raiz);

        conectar.addActionListener(e -> conectar());
        desconectar.addActionListener(e -> desconectar("Desconectado."));
        nombre.addActionListener(e -> conectar());
        nueva.addActionListener(e -> publicar());
        simular.addActionListener(e -> alternarSimulador());
        pujar.addActionListener(e -> pujar());
        monto.addActionListener(e -> pujar());
        consultarMonto.addActionListener(e -> consultarMontoMasAlto());
        consultarGanador.addActionListener(e -> consultarGanador());
        consultarCierre.addActionListener(e -> consultarCierre());
        tabla.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                cargarDetalle();
            }
        });

        // Cuenta regresiva: se recalcula cada medio segundo con la hora estimada del servidor.
        new Timer(500, e -> {
            modelo.refrescar();
            pintarTiempo();
        }).start();

        mostrarDetalle(null);
        actualizarControles();
        setPreferredSize(new Dimension(1280, 740));
        pack();
        setLocationRelativeTo(null);
    }

    /**
     * Rellena los datos de conexión (desde la línea de comandos).
     *
     * @param servidor host
     * @param numero   puerto
     * @param usuario  nombre de usuario (puede ser {@code null})
     */
    public void prellenar(String servidor, int numero, String usuario) {
        host.setText(servidor);
        puerto.setText(String.valueOf(numero));
        if (usuario != null) {
            nombre.setText(usuario);
        }
    }

    // ------------------------------------------------------------------ construcción

    private JPanel panelConexion() {
        JPanel conexion = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        conexion.add(new JLabel("Servidor:"));
        conexion.add(host);
        conexion.add(new JLabel("Puerto:"));
        conexion.add(puerto);
        conexion.add(new JLabel("Usuario:"));
        conexion.add(nombre);
        conexion.add(conectar);
        conexion.add(desconectar);

        JPanel acciones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
        acciones.add(nueva);
        acciones.add(new JLabel("  Postores automáticos:"));
        acciones.add(cantidadPostores);
        acciones.add(simular);

        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder("Conexión con el servidor"));
        panel.add(conexion, BorderLayout.WEST);
        panel.add(acciones, BorderLayout.EAST);
        return panel;
    }

    private JComponent panelLista() {
        tabla.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tabla.setFillsViewportHeight(true);
        tabla.setRowHeight(22);
        int[] anchos = {30, 170, 70, 115, 50, 95, 110, 170};
        for (int i = 0; i < anchos.length; i++) {
            tabla.getColumnModel().getColumn(i).setPreferredWidth(anchos[i]);
        }
        JScrollPane scroll = new JScrollPane(tabla);
        scroll.setBorder(BorderFactory.createTitledBorder("Subastas (se actualizan solas)"));
        scroll.setPreferredSize(new Dimension(820, 400));
        return scroll;
    }

    private JComponent panelDetalle() {
        descripcion.setEditable(false);
        descripcion.setLineWrap(true);
        descripcion.setWrapStyleWord(true);
        descripcion.setOpaque(false);

        JPanel cabecera = new JPanel(new BorderLayout(0, 2));
        cabecera.add(titulo, BorderLayout.NORTH);
        cabecera.add(vendedor, BorderLayout.CENTER);
        cabecera.add(descripcion, BorderLayout.SOUTH);

        JPanel datos = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 4, 2, 12);
        c.anchor = GridBagConstraints.WEST;
        dato(datos, c, 0, 0, "Puja más alta", pujaActual);
        dato(datos, c, 0, 1, "Tiempo restante", restante);
        dato(datos, c, 1, 0, "Va ganando", vaGanando);
        dato(datos, c, 1, 1, "Estado", estadoSubasta);
        dato(datos, c, 2, 0, "Precio inicial", precioInicial);
        dato(datos, c, 2, 1, "Incremento mínimo", incrementoMinimo);
        c.gridx = 0;
        c.gridy = 6;
        c.gridwidth = 2;
        datos.add(new JLabel("Cierra el:"), c);
        c.gridy = 7;
        datos.add(cierra, c);

        JPanel zonaPuja = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 2));
        zonaPuja.setBorder(BorderFactory.createTitledBorder("Su puja ($)"));
        zonaPuja.add(monto);
        zonaPuja.add(pujar);

        JPanel consultas = new JPanel(new BorderLayout(0, 2));
        consultas.setBorder(BorderFactory.createTitledBorder("Consultar al servidor"));
        JPanel botones = new JPanel(new GridLayout(1, 3, 6, 0));
        botones.add(consultarMonto);
        botones.add(consultarGanador);
        botones.add(consultarCierre);
        consultas.add(botones, BorderLayout.NORTH);
        consultas.add(respuestaConsulta, BorderLayout.CENTER);

        JPanel acciones = new JPanel(new BorderLayout());
        acciones.add(zonaPuja, BorderLayout.NORTH);
        acciones.add(consultas, BorderLayout.SOUTH);

        JList<String> lista = new JList<>(historial);
        lista.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane scrollHistorial = new JScrollPane(lista);
        scrollHistorial.setBorder(BorderFactory.createTitledBorder("Historial de pujas (la más reciente arriba)"));
        scrollHistorial.setPreferredSize(new Dimension(300, 150));

        JPanel arriba = new JPanel(new BorderLayout(0, 8));
        arriba.add(cabecera, BorderLayout.NORTH);
        JPanel datosIzquierda = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        datosIzquierda.add(datos);
        arriba.add(datosIzquierda, BorderLayout.CENTER);
        arriba.add(acciones, BorderLayout.SOUTH);

        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 6));
        panel.add(arriba, BorderLayout.NORTH);
        panel.add(scrollHistorial, BorderLayout.CENTER);
        return panel;
    }

    private static void dato(JPanel panel, GridBagConstraints c, int fila, int columna, String nombre, JLabel valor) {
        c.gridx = columna;
        c.gridy = fila * 2;
        c.gridwidth = 1;
        JLabel e = new JLabel(nombre);
        e.setForeground(Color.DARK_GRAY);
        panel.add(e, c);
        c.gridy = fila * 2 + 1;
        panel.add(valor, c);
    }

    // ------------------------------------------------------------------ conexión

    private void conectar() {
        if (cliente != null) {
            return;
        }
        String servidor = host.getText().strip();
        String usuario = nombre.getText().strip();
        int numero;
        try {
            numero = Integer.parseInt(puerto.getText().strip());
        } catch (NumberFormatException e) {
            avisar("El puerto debe ser un número.", true);
            return;
        }
        conectar.setEnabled(false);
        avisar("Conectando con " + servidor + ":" + numero + "…", false);
        enFondo(() -> {
            ClienteSubastas c = ClienteSubastas.conectar(servidor, numero);
            c.agregarOyenteTrafico((enviado, linea) ->
                    SwingUtilities.invokeLater(() -> anotar(trafico, (enviado ? "→ " : "← ") + linea)));
            try {
                Usuario u = c.iniciarSesion(usuario);
                c.agregarOyente(new OyenteVentana());
                List<ResumenSubasta> lista = c.listarSubastas();
                return () -> {
                    cliente = c;
                    modelo.setUsuario(u.nombre());
                    modelo.reemplazar(lista);
                    setTitle("Simulacro de subastas — " + u.nombre() + " @ " + c.getServidor());
                    avisar("Conectado como " + u.nombre() + " a " + c.getServidor() + ".", false);
                    anotar(actividad, "Sesión iniciada como " + u.nombre() + ".");
                    actualizarControles();
                    if (modelo.getRowCount() > 0) {
                        tabla.setRowSelectionInterval(0, 0);
                    }
                };
            } catch (RuntimeException e) {
                c.cerrarSesion();
                throw e;
            }
        }, () -> actualizarControles());
    }

    private void desconectar(String motivo) {
        ClienteSubastas c = cliente;
        cliente = null;
        detenerSimulador();
        if (c != null) {
            fondo.execute(c::cerrarSesion);
        }
        modelo.reemplazar(List.of());
        mostrarDetalle(null);
        setTitle("Simulacro de subastas — Cliente");
        avisar(motivo, false);
        anotar(actividad, motivo);
        actualizarControles();
    }

    private void salir() {
        detenerSimulador();
        ClienteSubastas c = cliente;
        cliente = null;
        if (c != null) {
            c.cerrarSesion();
        }
        fondo.shutdownNow();
        dispose();
    }

    private void actualizarControles() {
        boolean con = cliente != null;
        conectar.setEnabled(!con);
        desconectar.setEnabled(con);
        host.setEnabled(!con);
        puerto.setEnabled(!con);
        nombre.setEnabled(!con);
        nueva.setEnabled(con);
        simular.setEnabled(con);
        cantidadPostores.setEnabled(con && simulador == null);
        simular.setText(simulador == null ? "Simular postores" : "Detener postores");
        boolean hayDetalle = con && detalle != null;
        consultarMonto.setEnabled(hayDetalle);
        consultarGanador.setEnabled(hayDetalle);
        consultarCierre.setEnabled(hayDetalle);
        boolean puedePujar = hayDetalle && abierta(detalle.resumen())
                && !detalle.resumen().vendedor().equals(nombreUsuario());
        pujar.setEnabled(puedePujar);
        monto.setEnabled(puedePujar);
    }

    // ------------------------------------------------------------------ subastas

    private void cargarDetalle() {
        ClienteSubastas c = cliente;
        int fila = tabla.getSelectedRow();
        if (c == null || fila < 0) {
            mostrarDetalle(null);
            return;
        }
        long id = modelo.en(tabla.convertRowIndexToModel(fila)).id();
        enFondo(() -> {
            DetalleSubasta d = c.verSubasta(id);
            EstadoCierre cierre = c.consultarCierre(id);
            long desfase = cierre.horaServidor() - System.currentTimeMillis();
            return () -> {
                desfaseServidor = desfase;
                if (seleccionada() == id) {
                    mostrarDetalle(d);
                }
            };
        }, null);
    }

    private void mostrarDetalle(DetalleSubasta d) {
        String montoAnterior = monto.getText();
        boolean mismaSubasta = d != null && detalle != null && detalle.resumen().id() == d.resumen().id();
        detalle = d;
        historial.clear();
        respuestaConsulta.setText(" ");
        if (d == null) {
            titulo.setText("Seleccione una subasta");
            vendedor.setText(" ");
            descripcion.setText("");
            for (JLabel l : new JLabel[]{precioInicial, incrementoMinimo, pujaActual, vaGanando, cierra, restante,
                    estadoSubasta}) {
                l.setText("—");
            }
            monto.setText("");
            actualizarControles();
            return;
        }
        ResumenSubasta s = d.resumen();
        titulo.setText("#" + s.id() + "  " + s.titulo());
        vendedor.setText("Vendedor: " + s.vendedor() + (s.vendedor().equals(nombreUsuario()) ? " (usted)" : ""));
        descripcion.setText(d.descripcion() == null || d.descripcion().isBlank() ? "(sin descripción)" : d.descripcion());
        precioInicial.setText(Dinero.formatear(s.precioInicial()));
        incrementoMinimo.setText(Dinero.formatear(s.incrementoMinimo()));
        pujaActual.setText(s.cantidadPujas() == 0 ? "Sin pujas" : Dinero.formatear(s.montoActual()));
        vaGanando.setText(s.mejorPostor() == null ? "—" : conUsted(s.mejorPostor()));
        cierra.setText(FECHA.format(Instant.ofEpochMilli(s.fechaCierre())));
        for (Puja p : d.pujas()) {
            historial.addElement(String.format("%-12s %12s  %s", p.postor(), Dinero.formatear(p.monto()),
                    LocalTime.ofInstant(Instant.ofEpochMilli(p.fecha()), ZoneId.systemDefault()).format(HORA)));
        }
        // Propone la puja mínima, salvo que el usuario esté escribiendo una mayor en la misma subasta.
        long minimo = s.pujaMinima();
        long escrito = leerMonto(montoAnterior);
        monto.setText(mismaSubasta && escrito >= minimo ? montoAnterior
                : String.format("%d.%02d", minimo / 100, minimo % 100));
        pintarTiempo();
        actualizarControles();
    }

    private void pintarTiempo() {
        if (detalle == null) {
            return;
        }
        ResumenSubasta s = detalle.resumen();
        if (s.estado() == EstadoSubasta.CERRADA) {
            restante.setText("Terminada");
            restante.setForeground(Color.DARK_GRAY);
            estadoSubasta.setText(s.ganador() == null ? "Cerrada, sin pujas" : "Cerrada — ganó " + conUsted(s.ganador()));
            estadoSubasta.setForeground(s.ganador() != null && s.ganador().equals(nombreUsuario()) ? VERDE : ROJO);
        } else {
            long ms = s.fechaCierre() - horaServidor();
            restante.setText(ModeloTablaSubastas.tiempo(ms));
            restante.setForeground(ms < 10_000 ? ROJO : Color.BLACK);
            estadoSubasta.setText(ms > 0 ? "Abierta" : "Cerrando…");
            estadoSubasta.setForeground(VERDE);
            if (ms <= 0 && pujar.isEnabled()) {
                actualizarControles();
            }
        }
    }

    private void publicar() {
        ClienteSubastas c = cliente;
        NuevaSubasta n = DialogoNuevaSubasta.pedir(this);
        if (c == null || n == null) {
            return;
        }
        enFondo(() -> {
            ResumenSubasta s = c.crearSubasta(n);
            return () -> {
                avisar("Subasta #" + s.id() + " publicada.", false);
                int fila = modelo.filaDe(s.id());
                if (fila >= 0) {
                    int vista = tabla.convertRowIndexToView(fila);
                    tabla.setRowSelectionInterval(vista, vista);
                }
            };
        }, null);
    }

    private void pujar() {
        ClienteSubastas c = cliente;
        if (c == null || detalle == null) {
            return;
        }
        long id = detalle.resumen().id();
        long centavos;
        try {
            centavos = Dinero.parsear(monto.getText());
        } catch (SubastaException e) {
            avisar(e.getMessage(), true);
            return;
        }
        enFondo(() -> {
            Puja p = c.pujar(id, centavos);
            return () -> {
                avisar("Puja aceptada: " + Dinero.formatear(p.monto()) + " en la subasta #" + id + ". Va ganando.", false);
                anotar(actividad, "Usted pujó " + Dinero.formatear(p.monto()) + " en #" + id + ".");
            };
        }, null);
    }

    private void consultarMontoMasAlto() {
        consultar(c -> {
            OfertaMaxima o = c.consultarMontoMasAlto(detalle.resumen().id());
            return o.monto() == null ? "Aún no hay pujas. Precio inicial: " + Dinero.formatear(o.precioInicial()) + "."
                    : "Monto más alto: " + Dinero.formatear(o.monto()) + ", de " + conUsted(o.postor()) + " ("
                    + o.cantidadPujas() + " pujas).";
        });
    }

    private void consultarGanador() {
        consultar(c -> {
            ResultadoSubasta r = c.consultarGanador(detalle.resumen().id());
            if (r.estado() == EstadoSubasta.ABIERTA) {
                return "La subasta sigue abierta: aún no hay ganador.";
            }
            return r.ganador() == null ? "Cerró sin pujas: no hay ganador."
                    : "Ganador: " + conUsted(r.ganador()) + " con " + Dinero.formatear(r.montoFinal()) + ".";
        });
    }

    private void consultarCierre() {
        consultar(c -> {
            EstadoCierre e = c.consultarCierre(detalle.resumen().id());
            desfaseServidor = e.horaServidor() - System.currentTimeMillis();
            return "Cierra el " + FECHA.format(Instant.ofEpochMilli(e.fechaCierre())) + " (hora del servidor). "
                    + (e.abierta() ? "Faltan " + ModeloTablaSubastas.tiempo(e.milisegundosRestantes()) + "." : "Ya cerró.");
        });
    }

    private void consultar(java.util.function.Function<ClienteSubastas, String> consulta) {
        ClienteSubastas c = cliente;
        if (c == null || detalle == null) {
            return;
        }
        respuestaConsulta.setForeground(Color.BLACK);
        respuestaConsulta.setText("Consultando…");
        enFondo(() -> {
            String texto = consulta.apply(c);
            return () -> respuestaConsulta.setText(texto);
        }, () -> respuestaConsulta.setText(" "));
    }

    // ------------------------------------------------------------------ simulador

    private void alternarSimulador() {
        if (simulador != null) {
            detenerSimulador();
            actualizarControles();
            avisar("Postores automáticos detenidos.", false);
            return;
        }
        ClienteSubastas c = cliente;
        if (c == null) {
            return;
        }
        String servidor = host.getText().strip();
        int numero = Integer.parseInt(puerto.getText().strip());
        int cantidad = (Integer) cantidadPostores.getValue();
        Supplier<com.subastas.protocolo.ServicioSubastas> fabrica = () -> ClienteSubastas.conectar(servidor, numero);
        SimuladorPostores nuevo = new SimuladorPostores(fabrica, cantidad, 1500,
                linea -> {
                    // Cada puja ya aparece como evento del servidor; aquí solo inicio, fin y fallos.
                    if (linea.startsWith("Simulador")) {
                        SwingUtilities.invokeLater(() -> anotar(actividad, linea));
                    }
                });
        simulador = nuevo;
        actualizarControles();
        enFondo(() -> {
            nuevo.iniciar();
            return () -> avisar(cantidad + " postores automáticos pujando.", false);
        }, () -> {
            simulador = null;
            actualizarControles();
        });
    }

    private void detenerSimulador() {
        SimuladorPostores s = simulador;
        simulador = null;
        if (s != null) {
            new Thread(s::detener, "detener-simulador").start();
        }
    }

    // ------------------------------------------------------------------ ayudas

    /**
     * Ejecuta {@code tarea} en el hilo de fondo; el {@link Runnable} que devuelve se ejecuta en el
     * hilo de Swing. Si falla, se muestra el mensaje y se ejecuta {@code alFallar} (puede ser null).
     */
    private void enFondo(Supplier<Runnable> tarea, Runnable alFallar) {
        fondo.execute(() -> {
            try {
                Runnable alTerminar = tarea.get();
                SwingUtilities.invokeLater(alTerminar);
            } catch (SubastaException e) {
                SwingUtilities.invokeLater(() -> {
                    avisar(e.getMessage() + "  [" + e.getCodigo() + "]", true);
                    anotar(actividad, "Rechazado: " + e.getMessage() + " [" + e.getCodigo() + "]");
                    if (alFallar != null) {
                        alFallar.run();
                    }
                });
            } catch (RuntimeException e) {
                SwingUtilities.invokeLater(() -> {
                    avisar("Error inesperado: " + e, true);
                    if (alFallar != null) {
                        alFallar.run();
                    }
                });
            }
        });
    }

    private long horaServidor() {
        return System.currentTimeMillis() + desfaseServidor;
    }

    private boolean abierta(ResumenSubasta s) {
        return s.estado() == EstadoSubasta.ABIERTA && s.fechaCierre() > horaServidor();
    }

    private long seleccionada() {
        int fila = tabla.getSelectedRow();
        return fila < 0 ? -1 : modelo.en(tabla.convertRowIndexToModel(fila)).id();
    }

    private String nombreUsuario() {
        ClienteSubastas c = cliente;
        return c == null || c.getUsuario() == null ? "" : c.getUsuario().nombre();
    }

    private String conUsted(String nombreUsuario) {
        return nombreUsuario.equals(nombreUsuario()) ? nombreUsuario + " (usted)" : nombreUsuario;
    }

    private static long leerMonto(String texto) {
        try {
            return Dinero.parsear(texto);
        } catch (SubastaException e) {
            return -1;
        }
    }

    private void avisar(String texto, boolean error) {
        estado.setForeground(error ? ROJO : Color.BLACK);
        estado.setText(texto);
    }

    private static JLabel etiqueta(float tamano, int estilo) {
        JLabel l = new JLabel("—");
        l.setFont(l.getFont().deriveFont(estilo, tamano));
        return l;
    }

    private static JTextArea areaTexto() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        return area;
    }

    private static void anotar(JTextArea area, String linea) {
        area.append("[" + LocalTime.now().format(HORA) + "] " + linea + "\n");
        int exceso = area.getDocument().getLength() - MAX_CARACTERES_TEXTO;
        if (exceso > 0) {
            area.replaceRange("", 0, exceso);
        }
        area.setCaretPosition(area.getDocument().getLength());
    }

    /** Lleva al hilo de Swing los eventos que envía el servidor. */
    private final class OyenteVentana implements EscuchaSubastas {
        @Override
        public void subastaActualizada(TipoEvento tipo, ResumenSubasta s) {
            SwingUtilities.invokeLater(() -> {
                modelo.actualizar(s);
                anotar(actividad, switch (tipo) {
                    case SUBASTA_CREADA -> s.vendedor() + " publicó #" + s.id() + " «" + s.titulo() + "» desde "
                            + Dinero.formatear(s.precioInicial());
                    case NUEVA_PUJA -> conUsted(s.mejorPostor()) + " pujó " + Dinero.formatear(s.montoActual())
                            + " en #" + s.id();
                    case SUBASTA_CERRADA -> "Cerró #" + s.id() + " «" + s.titulo() + "»: "
                            + (s.ganador() == null ? "sin pujas" : "ganó " + conUsted(s.ganador()) + " con "
                            + Dinero.formatear(s.montoActual()));
                });
                if (tipo == TipoEvento.SUBASTA_CERRADA && s.ganador() != null && s.ganador().equals(nombreUsuario())) {
                    avisar("¡Ganó la subasta #" + s.id() + " «" + s.titulo() + "» por "
                            + Dinero.formatear(s.montoActual()) + "!", false);
                }
                if (s.id() == seleccionada()) {
                    cargarDetalle();
                } else if (seleccionada() < 0 && modelo.getRowCount() > 0) {
                    tabla.setRowSelectionInterval(0, 0);
                }
            });
        }

        @Override
        public void conexionPerdida() {
            SwingUtilities.invokeLater(() -> {
                if (cliente != null) {
                    desconectar("Se perdió la conexión con el servidor.");
                    avisar("Se perdió la conexión con el servidor.", true);
                }
            });
        }
    }
}
