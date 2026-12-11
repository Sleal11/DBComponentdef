package subastas.servidor.reglas;

/**
 * Se lanza cuando una operación incumple una regla del negocio (pujar poco, pujar en una subasta
 * cerrada, pagar dos veces...). El mensaje se envía tal cual al usuario y la transacción se
 * deshace.
 */
public class ReglaNegocioException extends RuntimeException {

    public ReglaNegocioException(String mensaje) {
        super(mensaje);
    }
}
