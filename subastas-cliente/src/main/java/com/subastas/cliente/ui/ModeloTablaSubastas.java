package com.subastas.cliente.ui;

import com.subastas.protocolo.Dinero;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;

import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/** Tabla de subastas del cliente; se actualiza fila a fila con los eventos del servidor. */
final class ModeloTablaSubastas extends AbstractTableModel {

    private static final String[] COLUMNAS = {"#", "Artículo", "Vendedor", "Puja actual", "Pujas", "Va ganando",
            "Tiempo restante", "Estado"};

    private final List<ResumenSubasta> filas = new ArrayList<>();
    private final LongSupplier horaServidor;
    private String yo;

    /**
     * @param horaServidor hora estimada del servidor (ms), para el tiempo restante
     */
    ModeloTablaSubastas(LongSupplier horaServidor) {
        this.horaServidor = horaServidor;
    }

    void setUsuario(String nombre) {
        yo = nombre;
        refrescar();
    }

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
        filas.add(0, s);   // las nuevas, arriba (como las devuelve el servidor)
        fireTableRowsInserted(0, 0);
    }

    void refrescar() {
        if (!filas.isEmpty()) {
            fireTableRowsUpdated(0, filas.size() - 1);
        }
    }

    ResumenSubasta en(int fila) {
        return filas.get(fila);
    }

    int filaDe(long id) {
        for (int i = 0; i < filas.size(); i++) {
            if (filas.get(i).id() == id) {
                return i;
            }
        }
        return -1;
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
        return columna == 0 || columna == 4 ? Long.class : String.class;
    }

    @Override
    public Object getValueAt(int fila, int columna) {
        ResumenSubasta s = filas.get(fila);
        return switch (columna) {
            case 0 -> s.id();
            case 1 -> s.titulo();
            case 2 -> s.vendedor();
            case 3 -> Dinero.formatear(s.montoActual()) + (s.cantidadPujas() == 0 ? " (inicial)" : "");
            case 4 -> (long) s.cantidadPujas();
            case 5 -> s.mejorPostor() == null ? "—" : marcar(s.mejorPostor());
            case 6 -> s.estado() == EstadoSubasta.ABIERTA ? tiempo(s.fechaCierre() - horaServidor.getAsLong()) : "—";
            default -> s.estado() == EstadoSubasta.ABIERTA ? "Abierta"
                    : s.ganador() == null ? "Cerrada (sin pujas)" : "Cerrada — ganó " + marcar(s.ganador());
        };
    }

    private String marcar(String nombre) {
        return nombre.equals(yo) ? nombre + " (usted)" : nombre;
    }

    /**
     * @param ms milisegundos restantes
     * @return {@code 1d 02h}, {@code 1h 05m}, {@code 04:59} o {@code cerrando…}
     */
    static String tiempo(long ms) {
        if (ms <= 0) {
            return "cerrando…";
        }
        long seg = (ms + 999) / 1000;
        if (seg >= 86_400) {
            return String.format("%dd %02dh", seg / 86_400, seg % 86_400 / 3600);
        }
        if (seg >= 3600) {
            return String.format("%dh %02dm", seg / 3600, seg % 3600 / 60);
        }
        return String.format("%02d:%02d", seg / 60, seg % 60);
    }
}
