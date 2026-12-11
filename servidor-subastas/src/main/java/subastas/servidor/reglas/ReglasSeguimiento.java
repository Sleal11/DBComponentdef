package subastas.servidor.reglas;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Lista de seguimiento ({@code watchlist}) y bandeja de notificaciones ({@code notifications}). */
public final class ReglasSeguimiento {

    private final Operacion op;

    public ReglasSeguimiento(Operacion op) {
        this.op = op;
    }

    public void seguir(UUID usuario, UUID idSubasta) {
        Subasta s = Subasta.cargar(op, idSubasta);
        if (s.idVendedor().equals(usuario)) {
            throw new ReglaNegocioException("No necesitas seguir tu propia subasta.");
        }
        op.actualizar("seguimiento.insertar", usuario, idSubasta);
    }

    public void dejarDeSeguir(UUID usuario, UUID idSubasta) {
        if (op.actualizar("seguimiento.eliminar", usuario, idSubasta) == 0) {
            throw new ReglaNegocioException("No estabas siguiendo esa subasta.");
        }
    }

    public List<Map<String, Object>> notificaciones(UUID usuario) {
        return op.filas("notificacion.listar", usuario);
    }

    /** @return cuántas notificaciones se marcaron como leídas */
    public int marcarLeidas(UUID usuario) {
        return op.actualizar("notificacion.marcarLeidas", usuario);
    }
}
