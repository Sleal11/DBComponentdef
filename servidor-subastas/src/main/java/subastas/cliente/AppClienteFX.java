package subastas.cliente;

import java.math.BigDecimal;
import java.net.URL;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import subastas.contrato.DatosSubasta;
import subastas.contrato.EventoServidor;
import subastas.contrato.Respuesta;
import subastas.contrato.TipoEvento;

/**
 * Interfaz gráfica del cliente (JavaFX).
 *
 * <ul>
 *   <li>Cabecera: servidor, puerto, botón Conectar y la sesión actual.</li>
 *   <li>Izquierda: operaciones agrupadas (cuenta, subasta seleccionada, consultas, simulador).</li>
 *   <li>Centro: tabla de resultados (las columnas salen de los datos) y eventos en vivo.</li>
 *   <li>Abajo: barra de estado.</li>
 * </ul>
 *
 * <p>Toda llamada al servidor corre en un hilo aparte y el resultado vuelve a la pantalla con
 * {@link Platform#runLater}: la ventana nunca se congela.</p>
 */
public class AppClienteFX extends Application {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final ClienteSocketSubastas servicio = new ClienteSocketSubastas();
    private final SimuladorSubastas simulador = new SimuladorSubastas(this::registrarEvento);
    private final ExecutorService red = Executors.newSingleThreadExecutor(r -> {
        Thread hilo = new Thread(r, "cliente-subastas-red");
        hilo.setDaemon(true);
        return hilo;
    });

    private final TextField campoHost = new TextField(ClienteSocketSubastas.HOST_PREDETERMINADO);
    private final TextField campoPuerto = new TextField(String.valueOf(ClienteSocketSubastas.PUERTO_PREDETERMINADO));
    private final TextField campoUsuario = new TextField();
    private final PasswordField campoClave = new PasswordField();
    private final TextField campoCorreo = new TextField();
    private final TextField campoNombre = new TextField();
    private final TextField campoMonto = new TextField();
    private final Label etiquetaSesion = new Label("Sin sesión");
    private final Label etiquetaSeleccion = new Label("Selecciona una subasta en la tabla");
    private final Label tituloResultados = new Label("Resultados");
    private final Label mensajeEstado = new Label("Sin conexión");
    private final Label contadorFilas = new Label("0 registros");
    private final TableView<Map<String, Object>> tabla = new TableView<>();
    private final ListView<String> eventos = new ListView<>();
    private final List<Node> controlesConConexion = new ArrayList<>();

    private Button botonConectar;
    private Button botonSimulador;
    private String idSeleccionado;
    private String tituloSeleccionado;
    private Function<ClienteSocketSubastas, Respuesta> ultimaLista;
    private String tituloUltimaLista;

    @Override
    public void start(Stage stage) {
        BorderPane raiz = new BorderPane();
        raiz.getStyleClass().add("app-root");
        raiz.setTop(crearCabecera());
        raiz.setLeft(crearPanelOperaciones());
        raiz.setCenter(crearPanelResultados());
        raiz.setBottom(crearBarraEstado());

        servicio.setOyenteEventos(evento -> Platform.runLater(() -> recibirEvento(evento)));
        servicio.setOyenteConexion(conectado -> Platform.runLater(() -> actualizarConexion(conectado)));
        tabla.getSelectionModel().selectedItemProperty().addListener((obs, anterior, fila) -> seleccionar(fila));
        actualizarConexion(false);

        Scene escena = new Scene(raiz, 1280, 780);
        URL estilos = AppClienteFX.class.getResource("/subastas/cliente/cliente.css");
        if (estilos != null) {
            escena.getStylesheets().add(estilos.toExternalForm());
        }
        stage.setTitle("Subastas en tiempo real — Cliente");
        stage.setScene(escena);
        stage.setMinWidth(1100);
        stage.setMinHeight(680);
        stage.show();
    }

    @Override
    public void stop() {
        simulador.close();
        servicio.close();
        red.shutdownNow();
    }

    public static void main(String[] args) {
        launch(args);
    }

    // ------------------------------------------------------------------ Construcción de la vista

    private Node crearCabecera() {
        Label marca = new Label("SUBASTAS EN TIEMPO REAL");
        marca.getStyleClass().add("brand-title");
        Label subtitulo = new Label("Cliente · PostgreSQL vía DBComponent · sockets");
        subtitulo.getStyleClass().add("brand-subtitle");
        VBox titulo = new VBox(2, marca, subtitulo);

        campoHost.getStyleClass().add("connection-field");
        campoPuerto.getStyleClass().add("connection-field");
        campoPuerto.setPrefColumnCount(5);
        botonConectar = new Button("Conectar");
        botonConectar.getStyleClass().add("primary-button");
        botonConectar.setOnAction(e -> alternarConexion());
        etiquetaSesion.getStyleClass().add("session-label");

        HBox conexion = new HBox(8, etiqueta("HOST"), campoHost, etiqueta("PUERTO"), campoPuerto, botonConectar);
        conexion.setAlignment(Pos.CENTER_RIGHT);
        conexion.getStyleClass().add("connection-panel");

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox fila = new HBox(16, titulo, espacio, etiquetaSesion, conexion);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("app-header");
        return fila;
    }

    private Node crearPanelOperaciones() {
        campoUsuario.setPromptText("usuario");
        campoClave.setPromptText("contraseña");
        campoCorreo.setPromptText("correo (solo para registrarse)");
        campoNombre.setPromptText("nombre completo (solo para registrarse)");
        campoMonto.setPromptText("monto, p. ej. 150.00");
        etiquetaSeleccion.getStyleClass().add("selection-label");
        etiquetaSeleccion.setWrapText(true);

        VBox panel = new VBox(10,
                seccion("CUENTA"),
                campoUsuario, campoClave, campoCorreo, campoNombre,
                botones(
                        boton("Iniciar sesión", "primary-button", this::iniciarSesion),
                        boton("Registrarse", "action-button", this::registrarse),
                        boton("Cerrar sesión", "action-button", () -> ejecutar("Sesión", ClienteSocketSubastas::cerrarSesion, true)),
                        boton("Mi perfil", "action-button", () -> ejecutar("Mi perfil", ClienteSocketSubastas::verPerfil, false))),

                seccion("SUBASTA SELECCIONADA"),
                etiquetaSeleccion,
                campoMonto,
                botones(
                        boton("Pujar", "primary-button", () -> conMonto(m -> conSeleccion(id -> s -> s.pujar(id, m)))),
                        boton("Puja automática", "action-button",
                                () -> conMonto(m -> conSeleccion(id -> s -> s.configurarPujaAutomatica(id, m)))),
                        boton("Comprar ya", "action-button", () -> conSeleccion(id -> s -> s.comprarYa(id))),
                        boton("Ver detalle", "action-button", this::verDetalle),
                        boton("Puja más alta", "action-button", () -> conSeleccion(id -> s -> s.pujaMasAlta(id))),
                        boton("Ganador", "action-button", () -> conSeleccion(id -> s -> s.ganador(id))),
                        boton("Tiempo restante", "action-button", () -> conSeleccion(id -> s -> s.tiempoRestante(id))),
                        boton("Seguir", "action-button", () -> conSeleccion(id -> s -> s.seguirSubasta(id))),
                        boton("Dejar de seguir", "action-button", () -> conSeleccion(id -> s -> s.dejarDeSeguir(id))),
                        boton("Pagar", "action-button", () -> conSeleccion(id -> s -> s.pagarSubasta(id))),
                        boton("Cancelar", "danger-button", () -> conSeleccion(id -> s -> s.cancelarSubasta(id)))),

                seccion("CONSULTAS"),
                botones(
                        boton("Subastas activas", "action-button", () -> listar("Subastas activas", s -> s.listarSubastas("active"))),
                        boton("Todas", "action-button", () -> listar("Todas las subastas", s -> s.listarSubastas(null))),
                        boton("Seguidas", "action-button", () -> listar("Subastas que sigo", ClienteSocketSubastas::listarSeguidas)),
                        boton("Notificaciones", "action-button", () -> listar("Notificaciones", ClienteSocketSubastas::listarNotificaciones)),
                        boton("Marcar leídas", "action-button",
                                () -> ejecutar("Notificaciones", ClienteSocketSubastas::marcarNotificacionesLeidas, true)),
                        boton("Pagos", "action-button", () -> listar("Pagos", ClienteSocketSubastas::listarPagos)),
                        boton("Categorías", "action-button", () -> listar("Categorías", ClienteSocketSubastas::listarCategorias)),
                        boton("Recargar saldo", "action-button", () -> conMonto(m -> ejecutar("Recarga", s -> s.recargarSaldo(m), true)))),

                seccion("VENDER"),
                botones(boton("Publicar subasta", "primary-button", this::publicarSubasta)),

                seccion("SIMULADOR"),
                botones(botonSimulador = boton("Iniciar simulador", "action-button", this::alternarSimulador)));
        panel.getStyleClass().add("action-sidebar");
        panel.setPadding(new Insets(14));
        panel.setPrefWidth(330);

        ScrollPane desplazable = new ScrollPane(panel);
        desplazable.setFitToWidth(true);
        desplazable.getStyleClass().add("sidebar-scroll");
        return desplazable;
    }

    private Node crearPanelResultados() {
        tituloResultados.getStyleClass().add("results-heading");
        tabla.getStyleClass().add("results-table");
        tabla.setPlaceholder(new Label("Conéctate y elige una consulta"));
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        VBox.setVgrow(tabla, Priority.ALWAYS);

        Label tituloEventos = new Label("Eventos en vivo");
        tituloEventos.getStyleClass().add("results-subtitle");
        eventos.getStyleClass().add("events-list");
        eventos.setPrefHeight(170);

        VBox panel = new VBox(10, tituloResultados, tabla, tituloEventos, eventos);
        panel.getStyleClass().add("results-panel");
        panel.setPadding(new Insets(14));
        return panel;
    }

    private Node crearBarraEstado() {
        mensajeEstado.getStyleClass().addAll("status-message", "status-neutral");
        contadorFilas.getStyleClass().add("record-count");
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox barra = new HBox(10, etiqueta("ESTADO"), mensajeEstado, espacio, contadorFilas);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.getStyleClass().add("status-bar");
        return barra;
    }

    private Label etiqueta(String texto) {
        Label label = new Label(texto);
        label.getStyleClass().add("field-label");
        return label;
    }

    private Label seccion(String texto) {
        Label label = new Label(texto);
        label.getStyleClass().add("section-heading");
        return label;
    }

    private Button boton(String texto, String estilo, Runnable accion) {
        Button boton = new Button(texto);
        boton.getStyleClass().add(estilo);
        boton.setOnAction(e -> accion.run());
        controlesConConexion.add(boton);
        return boton;
    }

    private FlowPane botones(Button... lista) {
        FlowPane fila = new FlowPane(6, 6, lista);
        fila.setPrefWrapLength(300);
        return fila;
    }

    // ------------------------------------------------------------------ Acciones

    private void alternarConexion() {
        if (servicio.estaConectado()) {
            simulador.close();
            servicio.close();
            return;
        }
        String host = campoHost.getText().trim();
        int puerto;
        try {
            puerto = Integer.parseInt(campoPuerto.getText().trim());
        } catch (NumberFormatException e) {
            estado("El puerto debe ser un número.", false);
            return;
        }
        botonConectar.setDisable(true);
        red.execute(() -> {
            try {
                servicio.conectar(host, puerto);
                Platform.runLater(() -> listar("Subastas activas", s -> s.listarSubastas("active")));
            } catch (Exception e) {
                Platform.runLater(() -> {
                    estado("No se pudo conectar a " + host + ":" + puerto + " (" + e.getMessage() + ")", false);
                    botonConectar.setDisable(false);
                });
            }
        });
    }

    private void iniciarSesion() {
        String usuario = campoUsuario.getText();
        String clave = campoClave.getText();
        ejecutar("Inicio de sesión", s -> s.iniciarSesion(usuario, clave), false, respuesta -> {
            Map<String, Object> perfil = respuesta.primeraFila();
            etiquetaSesion.setText(perfil.get("username") + " · saldo $" + perfil.get("balance"));
            listar("Subastas activas", s -> s.listarSubastas("active"));
        });
    }

    private void registrarse() {
        String usuario = campoUsuario.getText();
        String clave = campoClave.getText();
        String correo = campoCorreo.getText();
        String nombre = campoNombre.getText();
        ejecutar("Registro", s -> s.registrarUsuario(usuario, correo, clave, nombre), false);
    }

    private void verDetalle() {
        conSeleccion(id -> s -> s.verSubasta(id), respuesta -> mostrarDetalle(respuesta.primeraFila()));
    }

    private void publicarSubasta() {
        red.execute(() -> {
            Respuesta categorias = servicio.listarCategorias();
            Platform.runLater(() -> new DialogoNuevaSubasta(categorias.datos()).mostrar()
                    .ifPresent(datos -> ejecutar("Publicar", s -> s.crearSubasta(datos), true)));
        });
    }

    private void alternarSimulador() {
        if (simulador.estaActivo()) {
            simulador.close();
            botonSimulador.setText("Iniciar simulador");
            estado("Simulador detenido.", true);
            return;
        }
        String host = campoHost.getText().trim();
        int puerto = Integer.parseInt(campoPuerto.getText().trim());
        new Thread(() -> {
            try {
                simulador.iniciar(host, puerto, 4, 3);
                Platform.runLater(() -> {
                    botonSimulador.setText("Detener simulador");
                    estado("Simulador: 4 postores automáticos pujando cada 3 s.", true);
                });
            } catch (Exception e) {
                Platform.runLater(() -> estado("No se pudo iniciar el simulador: " + e.getMessage(), false));
            }
        }, "arranque-simulador").start();
    }

    // ------------------------------------------------------------------ Ejecución en segundo plano

    private void listar(String titulo, Function<ClienteSocketSubastas, Respuesta> consulta) {
        ultimaLista = consulta;
        tituloUltimaLista = titulo;
        ejecutar(titulo, consulta, false, respuesta -> mostrarFilas(titulo, respuesta.datos()));
    }

    /** @param refrescar si es {@code true}, al terminar se repite la última lista mostrada */
    private void ejecutar(String titulo, Function<ClienteSocketSubastas, Respuesta> operacion, boolean refrescar) {
        ejecutar(titulo, operacion, refrescar, respuesta -> {
            if (!respuesta.datos().isEmpty() && !refrescar) {
                mostrarFilas(titulo, respuesta.datos());
            }
        });
    }

    private void ejecutar(String titulo, Function<ClienteSocketSubastas, Respuesta> operacion, boolean refrescar,
            Consumer<Respuesta> alTerminar) {
        red.execute(() -> {
            Respuesta resultado = operacion.apply(servicio);
            Platform.runLater(() -> {
                estado(titulo + ": " + resultado.mensaje(), resultado.ok());
                if (resultado.ok()) {
                    alTerminar.accept(resultado);
                    if (refrescar) {
                        refrescarUltimaLista();
                        actualizarSesion();
                    }
                }
            });
        });
    }

    private void conSeleccion(Function<String, Function<ClienteSocketSubastas, Respuesta>> accion) {
        conSeleccion(accion, null);
    }

    private void conSeleccion(Function<String, Function<ClienteSocketSubastas, Respuesta>> accion,
            Consumer<Respuesta> alTerminar) {
        if (idSeleccionado == null) {
            estado("Primero selecciona una subasta en la tabla.", false);
            return;
        }
        Function<ClienteSocketSubastas, Respuesta> operacion = accion.apply(idSeleccionado);
        if (alTerminar == null) {
            ejecutar(tituloSeleccionado, operacion, true);
        } else {
            ejecutar(tituloSeleccionado, operacion, false, alTerminar);
        }
    }

    private void refrescarUltimaLista() {
        if (ultimaLista != null) {
            listar(tituloUltimaLista, ultimaLista);
        }
    }

    private void actualizarSesion() {
        red.execute(() -> {
            Respuesta perfil = servicio.verPerfil();
            Platform.runLater(() -> etiquetaSesion.setText(perfil.ok()
                    ? perfil.primeraFila().get("username") + " · saldo $" + perfil.primeraFila().get("balance")
                            + " · " + perfil.primeraFila().get("unread_notifications") + " sin leer"
                    : "Sin sesión"));
        });
    }

    // ------------------------------------------------------------------ Presentación

    private void mostrarFilas(String titulo, List<Map<String, Object>> filas) {
        tituloResultados.setText(titulo);
        tabla.getColumns().clear();
        if (!filas.isEmpty()) {
            for (String clave : filas.get(0).keySet()) {
                if (Etiquetas.OCULTAS.contains(clave) || filas.get(0).get(clave) instanceof List<?>) {
                    continue;
                }
                TableColumn<Map<String, Object>, String> columna = new TableColumn<>(Etiquetas.columna(clave));
                columna.setCellValueFactory(celda -> new ReadOnlyStringWrapper(Etiquetas.valor(celda.getValue().get(clave))));
                columna.setVisible(!"id".equals(clave));
                tabla.getColumns().add(columna);
            }
        }
        tabla.getItems().setAll(filas);
        contadorFilas.setText(filas.size() + " registros");
        reseleccionar();
    }

    /** Ficha de una subasta: campos simples como «Campo / Valor» y las listas resumidas. */
    private void mostrarDetalle(Map<String, Object> detalle) {
        List<Map<String, Object>> filas = new ArrayList<>();
        detalle.forEach((clave, valor) -> {
            if (valor instanceof List<?> lista) {
                StringBuilder texto = new StringBuilder();
                for (Object elemento : lista) {
                    if (elemento instanceof Map<?, ?> mapa) {
                        List<String> partes = new ArrayList<>();
                        mapa.forEach((k, v) -> partes.add(Etiquetas.valor(v)));
                        texto.append(String.join(" · ", partes)).append('\n');
                    }
                }
                valor = lista.isEmpty() ? "(ninguna)" : texto.toString().strip();
            }
            Map<String, Object> fila = new LinkedHashMap<>();
            fila.put("campo", Etiquetas.columna(clave));
            fila.put("valor", valor);
            filas.add(fila);
        });
        ultimaLista = null;
        mostrarFilas("Detalle: " + detalle.get("title"), filas);
    }

    private void seleccionar(Map<String, Object> fila) {
        if (fila != null && fila.get("id") != null && fila.get("title") != null) {
            idSeleccionado = fila.get("id").toString();
            tituloSeleccionado = fila.get("title").toString();
            etiquetaSeleccion.setText("«" + tituloSeleccionado + "» · " + Etiquetas.valor(fila.get("status"))
                    + " · precio $" + fila.get("current_price"));
        }
    }

    private void reseleccionar() {
        if (idSeleccionado == null) {
            return;
        }
        tabla.getItems().stream()
                .filter(fila -> idSeleccionado.equals(String.valueOf(fila.get("id"))))
                .findFirst()
                .ifPresent(fila -> tabla.getSelectionModel().select(fila));
    }

    private void recibirEvento(EventoServidor evento) {
        registrarEvento((evento.tipoEvento() == TipoEvento.NOTIFICACION ? "🔔 " : "") + evento.mensaje());
        if (evento.tipoEvento() == TipoEvento.NOTIFICACION) {
            actualizarSesion();
        } else {
            refrescarUltimaLista();
        }
    }

    private void registrarEvento(String texto) {
        Runnable agregar = () -> {
            eventos.getItems().add(0, LocalTime.now().format(HORA) + "  " + texto);
            if (eventos.getItems().size() > 200) {
                eventos.getItems().remove(200, eventos.getItems().size());
            }
        };
        if (Platform.isFxApplicationThread()) {
            agregar.run();
        } else {
            Platform.runLater(agregar);
        }
    }

    private void actualizarConexion(boolean conectado) {
        botonConectar.setDisable(false);
        botonConectar.setText(conectado ? "Desconectar" : "Conectar");
        campoHost.setDisable(conectado);
        campoPuerto.setDisable(conectado);
        controlesConConexion.forEach(control -> control.setDisable(!conectado));
        if (!conectado) {
            etiquetaSesion.setText("Sin sesión");
            botonSimulador.setText("Iniciar simulador");
        }
        estado(conectado ? "Conectado al servidor." : "Sin conexión.", conectado);
    }

    private void estado(String texto, boolean ok) {
        mensajeEstado.setText(texto);
        mensajeEstado.getStyleClass().removeAll("status-neutral", "status-success", "status-error");
        mensajeEstado.getStyleClass().add(ok ? "status-success" : "status-error");
    }

    /** Lee el campo «monto» y, si es un número, ejecuta la acción con él. */
    private void conMonto(Consumer<BigDecimal> accion) {
        String texto = campoMonto.getText().trim().replace(',', '.');
        try {
            accion.accept(new BigDecimal(texto));
        } catch (NumberFormatException e) {
            estado("Escribe un monto válido, por ejemplo 150.00", false);
        }
    }

    // ------------------------------------------------------------------ Diálogo «Publicar subasta»

    /** Formulario con los campos de {@code auctions} que llena el vendedor. */
    private static final class DialogoNuevaSubasta {

        private record Opcion(String codigo, String texto) {
            @Override
            public String toString() {
                return texto;
            }
        }

        private final Dialog<DatosSubasta> dialogo = new Dialog<>();

        DialogoNuevaSubasta(List<Map<String, Object>> categorias) {
            dialogo.setTitle("Publicar subasta");
            dialogo.setHeaderText("Datos de la subasta (tabla auctions)");
            TextField titulo = new TextField();
            TextArea descripcion = new TextArea();
            descripcion.setPrefRowCount(3);
            ComboBox<Opcion> categoria = new ComboBox<>();
            for (Map<String, Object> c : categorias) {
                String padre = c.get("parent_name") == null ? "" : c.get("parent_name") + " › ";
                categoria.getItems().add(new Opcion(String.valueOf(c.get("id")), padre + c.get("name")));
            }
            ComboBox<Opcion> condicion = new ComboBox<>();
            condicion.getItems().addAll(new Opcion("new", "Nuevo"), new Opcion("used", "Usado"),
                    new Opcion("refurbished", "Reacondicionado"));
            condicion.getSelectionModel().selectFirst();
            TextField inicial = new TextField("100.00");
            TextField reserva = new TextField();
            TextField compraYa = new TextField();
            TextField incremento = new TextField("5.00");
            TextField minutosInicio = new TextField("0");
            TextField duracion = new TextField("5");
            TextField imagen = new TextField();
            reserva.setPromptText("opcional");
            compraYa.setPromptText("opcional");
            imagen.setPromptText("https://... (opcional)");

            GridPane grilla = new GridPane();
            grilla.setHgap(10);
            grilla.setVgap(8);
            Object[][] filas = {{"Título", titulo}, {"Descripción", descripcion}, {"Categoría", categoria},
                    {"Condición", condicion}, {"Precio inicial", inicial}, {"Precio de reserva", reserva},
                    {"Comprar ya", compraYa}, {"Incremento mínimo", incremento},
                    {"Empieza en (minutos)", minutosInicio}, {"Duración (minutos)", duracion}, {"Imagen (URL)", imagen}};
            for (int i = 0; i < filas.length; i++) {
                grilla.add(new Label((String) filas[i][0]), 0, i);
                grilla.add((Node) filas[i][1], 1, i);
            }
            dialogo.getDialogPane().setContent(grilla);
            dialogo.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            dialogo.setResultConverter(boton -> {
                if (boton != ButtonType.OK) {
                    return null;
                }
                Opcion cat = categoria.getValue();
                return new DatosSubasta(titulo.getText(), descripcion.getText(),
                        cat == null ? -1 : Integer.parseInt(cat.codigo()), condicion.getValue().codigo(),
                        decimal(inicial.getText()), decimal(reserva.getText()), decimal(compraYa.getText()),
                        decimal(incremento.getText()), entero(minutosInicio.getText()), entero(duracion.getText()),
                        imagen.getText().isBlank() ? List.of() : List.of(imagen.getText().trim()));
            });
        }

        Optional<DatosSubasta> mostrar() {
            try {
                return dialogo.showAndWait();
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        }

        private static BigDecimal decimal(String texto) {
            String limpio = texto.trim().replace(',', '.');
            if (limpio.isEmpty()) {
                return null;
            }
            try {
                return new BigDecimal(limpio);
            } catch (NumberFormatException e) {
                return BigDecimal.ZERO;   // el servidor responderá con el motivo
            }
        }

        private static int entero(String texto) {
            try {
                return Integer.parseInt(texto.trim());
            } catch (NumberFormatException e) {
                return -1;   // el servidor responderá con el motivo
            }
        }
    }
}
