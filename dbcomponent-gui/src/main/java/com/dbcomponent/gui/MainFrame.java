package com.dbcomponent.gui;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.gui.panel.AbstractDemoPanel;
import com.dbcomponent.gui.panel.ConnectionPanel;
import com.dbcomponent.gui.panel.DataModelPanel;
import com.dbcomponent.gui.panel.MetadataPanel;
import com.dbcomponent.gui.panel.NamedQueryPanel;
import com.dbcomponent.gui.panel.SqlQueryPanel;
import com.dbcomponent.gui.panel.TransactionPanel;
import com.dbcomponent.gui.util.BackgroundTasks;

import javax.swing.BorderFactory;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import java.awt.BorderLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Ventana principal: una pestaña por sección del enunciado.
 *
 * <p>Cada panel recibe <b>solo la interfaz que necesita</b> del componente (segregación de
 * interfaces): por ejemplo, {@link MetadataPanel} recibe {@code MetadataOperations} y no podría
 * ejecutar un {@code COMMIT} aunque quisiera.</p>
 */
public final class MainFrame extends JFrame {

    private static final long serialVersionUID = 1L;

    private final transient DBComponent db;
    private final List<AbstractDemoPanel> panels = new ArrayList<>();
    private final JLabel statusBar = new JLabel();

    /**
     * @param db componente a demostrar
     */
    public MainFrame(DBComponent db) {
        super("DBComponent — Aplicación de demostración");
        this.db = db;

        JTabbedPane tabs = new JTabbedPane();
        addPanel(tabs, new ConnectionPanel(db, this::connectionChanged));
        addPanel(tabs, new SqlQueryPanel(db));
        addPanel(tabs, new NamedQueryPanel(db));
        addPanel(tabs, new TransactionPanel(db, db));
        addPanel(tabs, new DataModelPanel(db));
        addPanel(tabs, new MetadataPanel(db));

        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() instanceof AbstractDemoPanel panel) {
                panel.onShown();
            }
        });

        statusBar.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(tabs, BorderLayout.CENTER);
        add(statusBar, BorderLayout.SOUTH);

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdown();
            }
        });
        setSize(1150, 760);
        setLocationRelativeTo(null);
        connectionChanged();
    }

    private void addPanel(JTabbedPane tabs, AbstractDemoPanel panel) {
        panels.add(panel);
        tabs.addTab(panel.getTitle(), panel);
    }

    /** Notifica a todos los paneles (polimorfismo: cada uno reacciona a su manera). */
    private void connectionChanged() {
        boolean connected = db.isConnected();
        panels.forEach(panel -> panel.onConnectionChanged(connected));
        if (!connected) {
            statusBar.setText("Sin conexión");
            return;
        }
        BackgroundTasks.run(db::getDatabaseInfo,
                info -> statusBar.setText("Conectado a " + info.productName() + " " + info.productVersion()),
                error -> statusBar.setText("Conectado"));
    }

    /** Cierra la conexión (con ROLLBACK si hay una transacción pendiente) antes de salir. */
    private void shutdown() {
        try {
            db.close();
        } catch (RuntimeException e) {
            // Se sale igualmente.
        }
        dispose();
        System.exit(0);
    }
}
