package subastas.servidor.reglas;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

/** Una fila de la tabla {@code users} con los datos que usan las reglas. */
public record Usuario(UUID id, String nombreUsuario, String hashClave, BigDecimal saldo) {

    /** @return el usuario; error de negocio si no existe */
    public static Usuario cargar(Operacion op, UUID id) {
        Map<String, Object> fila = op.fila("usuario.porId", id);
        if (fila == null) {
            throw new ReglaNegocioException("El usuario de la sesión ya no existe.");
        }
        return desdeFila(fila);
    }

    /** @return el usuario o {@code null} si no hay nadie con ese nombre */
    public static Usuario buscarPorNombre(Operacion op, String nombreUsuario) {
        Map<String, Object> fila = op.fila("usuario.porNombre", nombreUsuario);
        return fila == null ? null : desdeFila(fila);
    }

    private static Usuario desdeFila(Map<String, Object> fila) {
        return new Usuario(
                Valores.uuid(fila.get("id")),
                (String) fila.get("username"),
                (String) fila.get("password_hash"),
                Valores.decimal(fila.get("balance")));
    }

    /** Lanza un error de negocio si el saldo no cubre el monto. */
    public void exigirSaldo(BigDecimal monto) {
        if (saldo.compareTo(monto) < 0) {
            throw new ReglaNegocioException("Saldo insuficiente: tienes " + Valores.dinero(saldo)
                    + " y necesitas " + Valores.dinero(monto) + ". Recarga saldo para continuar.");
        }
    }
}
