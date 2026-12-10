package com.subastas.protocolo;

import com.subastas.protocolo.modelo.DetalleSubasta;
import com.subastas.protocolo.modelo.EstadoCierre;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.OfertaMaxima;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResultadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;

import java.util.List;

/**
 * Contrato del simulacro de subastas: todo lo que un cliente puede pedirle al servidor.
 *
 * <p>Tiene dos implementaciones: en el cliente, una que envía cada llamada por el socket; en el
 * servidor, una que la ejecuta contra la base de datos. Quien usa el contrato no sabe cuál de las
 * dos tiene delante.</p>
 *
 * <p>Los montos están en <b>centavos</b> y las fechas en milisegundos desde 1970, según la hora
 * del servidor. Cualquier operación puede lanzar {@link SubastaException} con un
 * {@link CodigoError} que indica la causa.</p>
 */
public interface ServicioSubastas extends AutoCloseable {

    /**
     * Identifica al usuario de esta sesión. Si el nombre no existe, se crea.
     *
     * @param nombre nombre de usuario (3 a 30 caracteres: letras, números, punto, guion o guion bajo)
     * @return el usuario identificado
     */
    Usuario iniciarSesion(String nombre);

    /**
     * @return todas las subastas, de la más reciente a la más antigua
     */
    List<ResumenSubasta> listarSubastas();

    /**
     * @param subastaId subasta
     * @return datos completos de la subasta, con su historial de pujas
     */
    DetalleSubasta verSubasta(long subastaId);

    /**
     * Publica una subasta cuyo vendedor es el usuario de la sesión.
     *
     * @param datos datos de la nueva subasta
     * @return la subasta creada
     */
    ResumenSubasta crearSubasta(NuevaSubasta datos);

    /**
     * Puja por una subasta abierta. La primera puja debe ser al menos el precio inicial; las
     * siguientes, al menos la puja más alta más el incremento mínimo.
     *
     * @param subastaId subasta
     * @param monto     monto en centavos
     * @return la puja registrada
     */
    Puja pujar(long subastaId, long monto);

    /**
     * @param subastaId subasta
     * @return la puja más alta, su postor y el número de pujas
     */
    OfertaMaxima consultarMontoMasAlto(long subastaId);

    /**
     * @param subastaId subasta
     * @return el ganador (solo cuando la subasta está cerrada) y el monto final
     */
    ResultadoSubasta consultarGanador(long subastaId);

    /**
     * @param subastaId subasta
     * @return cuándo cierra la subasta, la hora del servidor y si sigue abierta
     */
    EstadoCierre consultarCierre(long subastaId);

    /** Termina la sesión. Llamarlo dos veces no tiene efecto. */
    void cerrarSesion();

    /** Equivale a {@link #cerrarSesion()}. */
    @Override
    default void close() {
        cerrarSesion();
    }
}
