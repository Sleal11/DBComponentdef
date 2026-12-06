package com.dbcomponent.gui.util;

import javax.swing.SwingUtilities;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Ejecuta las operaciones de base de datos fuera del hilo de eventos de Swing, para que la
 * ventana no se congele.
 *
 * <p>Usa un único hilo: las operaciones se ejecutan de una en una y en orden, porque una conexión
 * JDBC no admite operaciones simultáneas.</p>
 */
public final class BackgroundTasks {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "dbcomponent-worker");
        thread.setDaemon(true);
        return thread;
    });

    private BackgroundTasks() {
    }

    /**
     * @param task      operación a ejecutar en segundo plano
     * @param onSuccess se invoca en el hilo de Swing con el resultado
     * @param onError   se invoca en el hilo de Swing si la operación lanza una excepción
     * @param <T>       tipo del resultado
     */
    public static <T> void run(Callable<T> task, Consumer<T> onSuccess, Consumer<Throwable> onError) {
        EXECUTOR.submit(() -> {
            try {
                T result = task.call();
                SwingUtilities.invokeLater(() -> onSuccess.accept(result));
            } catch (Throwable error) {
                SwingUtilities.invokeLater(() -> onError.accept(error));
            }
        });
    }
}
