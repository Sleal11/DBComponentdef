package com.dbcomponent.gui;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.core.DBComponentFactory;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Punto de entrada de la aplicación de demostración.
 *
 * <p>Es la <b>raíz de composición</b>: el único lugar de la aplicación que conoce cómo se crea el
 * componente ({@link DBComponentFactory}). A partir de aquí todo se maneja a través de la interfaz
 * {@link DBComponent}.</p>
 */
public final class DemoApplication {

    private DemoApplication() {
    }

    /**
     * @param args no se usan
     */
    public static void main(String[] args) {
        DBComponent db = DBComponentFactory.create();
        SwingUtilities.invokeLater(() -> {
            useNimbusLookAndFeel();
            new MainFrame(db).setVisible(true);
        });
    }

    private static void useNimbusLookAndFeel() {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    return;
                }
            }
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException e) {
            // Se mantiene el aspecto por defecto.
        }
    }
}
