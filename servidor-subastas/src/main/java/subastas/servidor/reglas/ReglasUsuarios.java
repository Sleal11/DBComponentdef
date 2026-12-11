package subastas.servidor.reglas;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Registro, inicio de sesión, perfil y recarga de saldo (tabla {@code users}). */
public final class ReglasUsuarios {

    /** Máximo que se puede recargar de una vez (evita errores de tipeo con muchos ceros). */
    static final BigDecimal RECARGA_MAXIMA = new BigDecimal("100000.00");

    private static final Pattern NOMBRE_USUARIO = Pattern.compile("[A-Za-z0-9_.]{3,50}");
    private static final Pattern CORREO = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
    private static final int LARGO_MINIMO_CLAVE = 6;

    private final Operacion op;

    public ReglasUsuarios(Operacion op) {
        this.op = op;
    }

    /** Crea la cuenta (saldo inicial 0) y le deja una notificación de bienvenida. */
    public UUID registrar(String usuario, String correo, String clave, String nombreCompleto) {
        String nombre = usuario == null ? "" : usuario.trim();
        if (!NOMBRE_USUARIO.matcher(nombre).matches()) {
            throw new ReglaNegocioException(
                    "El nombre de usuario debe tener de 3 a 50 caracteres: letras, números, «_» o «.».");
        }
        String email = Valores.texto(correo, "el correo", 1, 100).toLowerCase();
        if (!CORREO.matcher(email).matches()) {
            throw new ReglaNegocioException("El correo no tiene un formato válido.");
        }
        if (clave == null || clave.length() < LARGO_MINIMO_CLAVE) {
            throw new ReglaNegocioException("La contraseña debe tener al menos " + LARGO_MINIMO_CLAVE + " caracteres.");
        }
        String completo = Valores.texto(nombreCompleto, "el nombre completo", 1, 100);
        if (op.contar("usuario.contarPorNombreOCorreo", nombre, email) > 0) {
            throw new ReglaNegocioException("Ya existe una cuenta con ese usuario o correo.");
        }
        UUID id = op.insertar("usuario.insertar", nombre, email, Contrasenas.generarHash(clave), completo,
                BigDecimal.ZERO.setScale(2));
        op.notificar(id, null, TipoNotificacion.SYSTEM,
                "¡Bienvenido, " + completo + "! Recarga saldo para empezar a pujar.");
        return id;
    }

    /** @return el id del usuario si la contraseña es correcta */
    public UUID autenticar(String usuario, String clave) {
        Usuario encontrado = usuario == null ? null : Usuario.buscarPorNombre(op, usuario.trim());
        if (encontrado == null || !Contrasenas.coincide(clave, encontrado.hashClave())) {
            throw new ReglaNegocioException("Usuario o contraseña incorrectos.");
        }
        return encontrado.id();
    }

    /** @return datos públicos del usuario (nunca el hash de la contraseña) */
    public Map<String, Object> perfil(UUID idUsuario) {
        Map<String, Object> fila = op.fila("usuario.porId", idUsuario);
        if (fila == null) {
            throw new ReglaNegocioException("El usuario de la sesión ya no existe.");
        }
        fila.remove("password_hash");
        fila.put("unread_notifications", op.contar("notificacion.contarNoLeidas", idUsuario));
        return fila;
    }

    /** Suma saldo al monedero simulado del usuario. */
    public Map<String, Object> recargar(UUID idUsuario, BigDecimal monto) {
        BigDecimal valor = Valores.montoPositivo(monto, "el monto a recargar");
        if (valor.compareTo(RECARGA_MAXIMA) > 0) {
            throw new ReglaNegocioException("Cada recarga admite como máximo " + Valores.dinero(RECARGA_MAXIMA) + ".");
        }
        op.actualizar("usuario.sumarSaldo", valor, idUsuario);
        op.notificar(idUsuario, null, TipoNotificacion.SYSTEM, "Recargaste " + Valores.dinero(valor) + " a tu saldo.");
        return perfil(idUsuario);
    }
}
