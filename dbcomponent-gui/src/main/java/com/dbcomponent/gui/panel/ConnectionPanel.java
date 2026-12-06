package com.dbcomponent.gui.panel;

import com.dbcomponent.api.ConnectionConfig;
import com.dbcomponent.api.ConnectionOperations;
import com.dbcomponent.api.DatabaseDescriptor;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Sección 1: seleccionar gestor, introducir los datos de conexión y conectar/desconectar.
 *
 * <p>La lista de gestores no está escrita en la GUI: se obtiene de
 * {@link ConnectionOperations#getSupportedDatabases()}. Si el componente incorpora un gestor
 * nuevo, aparece aquí sin modificar este panel. Los campos se habilitan según el gestor sea de
 * servidor o de archivo ({@link DatabaseDescriptor#fileBased()}).</p>
 */
public final class ConnectionPanel extends AbstractDemoPanel {

    private static final long serialVersionUID = 1L;

    private final transient ConnectionOperations connection;
    private final transient Runnable connectionListener;

    private final JComboBox<DatabaseDescriptor> databaseCombo;
    private final JTextField hostField = new JTextField("localhost", 24);
    private final JTextField portField = new JTextField(6);
    private final JTextField databaseField = new JTextField("postgres", 24);
    private final JTextField userField = new JTextField("postgres", 24);
    private final JPasswordField passwordField = new JPasswordField(24);
    private final JTextField fileField = new JTextField(
            Path.of(System.getProperty("user.home"), "dbcomponent-demo.db").toString(), 32);
    private final JButton browseButton = new JButton("Examinar...");
    private final JButton connectButton = new JButton("Conectar");
    private final JButton disconnectButton = new JButton("Desconectar");
    private final JLabel statusLabel = new JLabel();

    private final List<JComponent> serverFields = new ArrayList<>();
    private final List<JComponent> fileFields = new ArrayList<>();

    /**
     * @param connection         operaciones de conexión del componente
     * @param connectionListener se invoca tras conectar o desconectar
     */
    public ConnectionPanel(ConnectionOperations connection, Runnable connectionListener) {
        this.connection = connection;
        this.connectionListener = connectionListener;
        this.databaseCombo = new JComboBox<>(connection.getSupportedDatabases().toArray(new DatabaseDescriptor[0]));

        add(hint("Seleccione el gestor e introduzca los datos de conexión. Para <b>SQLite</b> basta con la "
                + "ruta del archivo (se crea si no existe). Para <b>PostgreSQL</b> se necesita un servidor en "
                + "ejecución."), BorderLayout.NORTH);
        add(buildForm(), BorderLayout.CENTER);

        databaseCombo.addActionListener(e -> updateFields());
        browseButton.addActionListener(e -> chooseFile());
        connectButton.addActionListener(e -> connect());
        disconnectButton.addActionListener(e -> disconnect());

        if (databaseCombo.getItemCount() > 1) {
            selectById("sqlite");   // SQLite por defecto: funciona sin instalar nada
        }
        updateFields();
        onConnectionChanged(false);
    }

    @Override
    public String getTitle() {
        return "1. Conexión";
    }

    private JPanel buildForm() {
        JPanel form = new JPanel(new GridBagLayout());
        int row = 0;
        addRow(form, row++, "Gestor:", databaseCombo, null);
        addRow(form, row++, "Servidor (host):", hostField, serverFields);
        addRow(form, row++, "Puerto:", portField, serverFields);
        addRow(form, row++, "Base de datos:", databaseField, serverFields);
        addRow(form, row++, "Usuario:", userField, serverFields);
        addRow(form, row++, "Contraseña:", passwordField, serverFields);

        JPanel fileRow = new JPanel(new BorderLayout(5, 0));
        fileRow.add(fileField, BorderLayout.CENTER);
        fileRow.add(browseButton, BorderLayout.EAST);
        fileFields.add(fileField);
        fileFields.add(browseButton);
        addRow(form, row++, "Archivo de base de datos:", fileRow, fileFields);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttons.add(connectButton);
        buttons.add(javax.swing.Box.createHorizontalStrut(8));
        buttons.add(disconnectButton);
        addRow(form, row++, "", buttons, null);
        addRow(form, row++, "Estado:", statusLabel, null);

        GridBagConstraints filler = new GridBagConstraints();
        filler.gridy = row;
        filler.weighty = 1;
        form.add(new JLabel(), filler);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.add(form, BorderLayout.NORTH);
        return wrapper;
    }

    private static void addRow(JPanel form, int row, String label, JComponent field, List<JComponent> group) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.anchor = GridBagConstraints.LINE_END;
        c.insets = new Insets(4, 4, 4, 8);
        JLabel jLabel = new JLabel(label);
        form.add(jLabel, c);
        c.gridx = 1;
        c.anchor = GridBagConstraints.LINE_START;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        form.add(field, c);
        if (group != null) {
            group.add(jLabel);
            group.add(field);
        }
    }

    private DatabaseDescriptor selected() {
        return (DatabaseDescriptor) databaseCombo.getSelectedItem();
    }

    private void selectById(String id) {
        for (int i = 0; i < databaseCombo.getItemCount(); i++) {
            if (databaseCombo.getItemAt(i).id().equals(id)) {
                databaseCombo.setSelectedIndex(i);
            }
        }
    }

    /** Habilita los campos que necesita el gestor seleccionado. */
    private void updateFields() {
        DatabaseDescriptor descriptor = selected();
        boolean editable = !connection.isConnected();
        boolean fileBased = descriptor != null && descriptor.fileBased();
        serverFields.forEach(c -> c.setEnabled(editable && !fileBased));
        fileFields.forEach(c -> c.setEnabled(editable && fileBased));
        databaseCombo.setEnabled(editable);
        if (descriptor != null && !fileBased && descriptor.defaultPort() > 0) {
            portField.setText(String.valueOf(descriptor.defaultPort()));
        }
    }

    private void chooseFile() {
        JFileChooser chooser = new JFileChooser(new File(fileField.getText()).getAbsoluteFile().getParentFile());
        chooser.setFileFilter(new FileNameExtensionFilter("Bases de datos SQLite (*.db, *.sqlite)", "db", "sqlite"));
        chooser.setAcceptAllFileFilterUsed(true);
        if (chooser.showDialog(this, "Seleccionar") == JFileChooser.APPROVE_OPTION) {
            fileField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private ConnectionConfig buildConfig() {
        DatabaseDescriptor descriptor = selected();
        ConnectionConfig.Builder builder = ConnectionConfig.builder(descriptor.id());
        if (descriptor.fileBased()) {
            return builder.database(fileField.getText().trim()).build();
        }
        Integer port = null;
        if (!portField.getText().isBlank()) {
            try {
                port = Integer.valueOf(portField.getText().trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("El puerto debe ser un número.");
            }
        }
        return builder.host(hostField.getText().trim())
                .port(port)
                .database(databaseField.getText().trim())
                .username(userField.getText().trim())
                .password(new String(passwordField.getPassword()))
                .build();
    }

    private void connect() {
        ConnectionConfig config;
        try {
            config = buildConfig();
        } catch (IllegalArgumentException e) {
            showError(e);
            return;
        }
        statusLabel.setText("Conectando...");
        connectButton.setEnabled(false);
        runTask(() -> {
            connection.connect(config);
            return null;
        }, ignored -> connectionListener.run(), error -> {
            onConnectionChanged(connection.isConnected());
            showError(error);
        });
    }

    private void disconnect() {
        runTask(() -> {
            connection.disconnect();
            return null;
        }, ignored -> connectionListener.run(), error -> {
            connectionListener.run();
            showError(error);
        });
    }

    @Override
    public void onConnectionChanged(boolean connected) {
        connectButton.setEnabled(!connected);
        disconnectButton.setEnabled(connected);
        updateFields();
        if (connected) {
            statusLabel.setText("Conectado a " + selected().displayName());
            statusLabel.setForeground(new Color(0, 128, 0));
        } else {
            statusLabel.setText("Sin conexión");
            statusLabel.setForeground(Color.DARK_GRAY);
        }
    }
}
