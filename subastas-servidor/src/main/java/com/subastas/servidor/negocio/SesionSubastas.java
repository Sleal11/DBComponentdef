package com.subastas.servidor.negocio;

import com.subastas.protocolo.CodigoError;
import com.subastas.protocolo.ServicioSubastas;
import com.subastas.protocolo.SubastaException;
import com.subastas.protocolo.modelo.DetalleSubasta;
import com.subastas.protocolo.modelo.EstadoCierre;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.OfertaMaxima;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResultadoSubasta;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;

import java.util.List;
import java.util.Objects;

/**
 * Implementación del contrato en el servidor: la sesión de un cliente. Recuerda quién inició sesión
 * y delega cada operación en el {@link MotorSubastas}. Hay una por cada conexión.
 */
public final class SesionSubastas implements ServicioSubastas {

    private final MotorSubastas motor;
    private volatile Usuario usuario;

    /**
     * @param motor motor compartido por todas las sesiones
     */
    public SesionSubastas(MotorSubastas motor) {
        this.motor = Objects.requireNonNull(motor, "motor");
    }

    /**
     * @return el usuario identificado, o {@code null}
     */
    public Usuario getUsuario() {
        return usuario;
    }

    @Override
    public Usuario iniciarSesion(String nombre) {
        usuario = motor.iniciarSesion(nombre);
        return usuario;
    }

    @Override
    public List<ResumenSubasta> listarSubastas() {
        identificado();
        return motor.listar();
    }

    @Override
    public DetalleSubasta verSubasta(long subastaId) {
        identificado();
        return motor.detalle(subastaId);
    }

    @Override
    public ResumenSubasta crearSubasta(NuevaSubasta datos) {
        return motor.crear(identificado(), datos);
    }

    @Override
    public Puja pujar(long subastaId, long monto) {
        return motor.pujar(identificado(), subastaId, monto);
    }

    @Override
    public OfertaMaxima consultarMontoMasAlto(long subastaId) {
        identificado();
        return motor.montoMasAlto(subastaId);
    }

    @Override
    public ResultadoSubasta consultarGanador(long subastaId) {
        identificado();
        return motor.ganador(subastaId);
    }

    @Override
    public EstadoCierre consultarCierre(long subastaId) {
        identificado();
        return motor.cierre(subastaId);
    }

    @Override
    public void cerrarSesion() {
        usuario = null;
    }

    private Usuario identificado() {
        Usuario actual = usuario;
        if (actual == null) {
            throw new SubastaException(CodigoError.NO_IDENTIFICADO, "Primero debe iniciar sesión con un nombre de usuario.");
        }
        return actual;
    }
}
