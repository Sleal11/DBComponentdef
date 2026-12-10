package com.subastas.cliente.ui;

import com.subastas.protocolo.Dinero;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.modelo.NuevaSubasta;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;

/** Formulario para publicar una subasta. Devuelve los datos validados, o {@code null} si se cancela. */
final class DialogoNuevaSubasta extends JDialog {

    private final JTextField titulo = new JTextField(28);
    private final JTextArea descripcion = new JTextArea(4, 28);
    private final JTextField precio = new JTextField("100.00", 10);
    private final JTextField incremento = new JTextField("5.00", 10);
    private final JSpinner duracion = new JSpinner(new SpinnerNumberModel(2, 1, 9999, 1));
    private final JComboBox<String> unidad = new JComboBox<>(new String[]{"minutos", "segundos", "horas", "días"});
    private final JLabel error = new JLabel(" ");
    private NuevaSubasta resultado;

    private DialogoNuevaSubasta(JFrame padre) {
        super(padre, "Publicar una subasta", true);
        descripcion.setLineWrap(true);
        descripcion.setWrapStyleWord(true);
        error.setForeground(new Color(170, 30, 30));

        JPanel campos = new JPanel(new GridBagLayout());
        campos.setBorder(BorderFactory.createEmptyBorder(10, 10, 4, 10));
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.anchor = GridBagConstraints.NORTHWEST;
        fila(campos, c, 0, "Artículo (título):", titulo);
        fila(campos, c, 1, "Descripción:", new JScrollPane(descripcion));
        fila(campos, c, 2, "Precio inicial ($):", precio);
        fila(campos, c, 3, "Incremento mínimo ($):", incremento);
        JPanel tiempo = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        tiempo.add(duracion);
        tiempo.add(unidad);
        fila(campos, c, 4, "Duración:", tiempo);
        c.gridx = 0;
        c.gridy = 5;
        c.gridwidth = 2;
        campos.add(error, c);

        JButton publicar = new JButton("Publicar");
        JButton cancelar = new JButton("Cancelar");
        publicar.addActionListener(e -> publicar());
        cancelar.addActionListener(e -> dispose());
        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        botones.add(cancelar);
        botones.add(publicar);

        getContentPane().add(campos, BorderLayout.CENTER);
        getContentPane().add(botones, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(publicar);
        pack();
        setLocationRelativeTo(padre);
    }

    /**
     * @param padre ventana principal
     * @return los datos, o {@code null} si se canceló
     */
    static NuevaSubasta pedir(JFrame padre) {
        DialogoNuevaSubasta d = new DialogoNuevaSubasta(padre);
        d.setVisible(true);
        return d.resultado;
    }

    private void publicar() {
        try {
            long segundos = ((Integer) duracion.getValue()).longValue() * switch (unidad.getSelectedIndex()) {
                case 1 -> 1;
                case 2 -> 3600;
                case 3 -> 86_400;
                default -> 60;
            };
            NuevaSubasta n = new NuevaSubasta(titulo.getText().strip(), descripcion.getText().strip(),
                    Dinero.parsear(precio.getText()), Dinero.parsear(incremento.getText()), segundos);
            n.validar();
            resultado = n;
            dispose();
        } catch (SubastaException | IllegalArgumentException e) {
            error.setText(e.getMessage());
            pack();
        }
    }

    private static void fila(JPanel panel, GridBagConstraints c, int y, String etiqueta, java.awt.Component campo) {
        c.gridx = 0;
        c.gridy = y;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        panel.add(new JLabel(etiqueta), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(campo, c);
    }
}
