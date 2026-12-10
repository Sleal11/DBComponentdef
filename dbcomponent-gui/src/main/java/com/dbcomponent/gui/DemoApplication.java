package com.dbcomponent.gui;

import com.dbcomponent.api.DBComponent;
import com.dbcomponent.core.DBComponentFactory;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class DemoApplication {

    private DemoApplication() {
    }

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
        }
    }
}
