package subastas.contrato;

/**
 * Catálogo de acciones que el cliente puede pedir al servidor.
 *
 * <p>Cada acción corresponde a un método de {@link ServicioSubastas}. Las que no requieren sesión
 * se pueden consultar sin haber iniciado sesión (ver el catálogo, una subasta, su ganador...).</p>
 */
public enum AccionContrato {

    // Usuarios
    REGISTRAR_USUARIO(false),
    INICIAR_SESION(false),
    CERRAR_SESION(true),
    VER_PERFIL(true),
    RECARGAR_SALDO(true),

    // Catálogo y subastas
    LISTAR_CATEGORIAS(false),
    LISTAR_SUBASTAS(false),
    VER_SUBASTA(false),
    CREAR_SUBASTA(true),
    CANCELAR_SUBASTA(true),

    // Pujas
    PUJAR(true),
    COMPRAR_YA(true),
    CONFIGURAR_PUJA_AUTOMATICA(true),
    PUJA_MAS_ALTA(false),
    GANADOR(false),
    TIEMPO_RESTANTE(false),

    // Seguimiento (watchlist)
    SEGUIR_SUBASTA(true),
    DEJAR_DE_SEGUIR(true),
    LISTAR_SEGUIDAS(true),

    // Notificaciones
    LISTAR_NOTIFICACIONES(true),
    MARCAR_NOTIFICACIONES_LEIDAS(true),

    // Pagos
    PAGAR_SUBASTA(true),
    LISTAR_PAGOS(true);

    private final boolean requiereSesion;

    AccionContrato(boolean requiereSesion) {
        this.requiereSesion = requiereSesion;
    }

    /** @return {@code true} si la acción solo puede usarla un usuario que inició sesión */
    public boolean requiereSesion() {
        return requiereSesion;
    }
}
