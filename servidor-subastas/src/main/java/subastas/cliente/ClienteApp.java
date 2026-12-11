package subastas.cliente;

/**
 * Punto de entrada del JAR del cliente. Lanza {@link AppClienteFX} desde una clase que NO
 * extiende {@code Application}: así el JAR con JavaFX incluido arranca con {@code java -jar}.
 */
public final class ClienteApp {

    private ClienteApp() {
    }

    public static void main(String[] args) {
        AppClienteFX.main(args);
    }
}
