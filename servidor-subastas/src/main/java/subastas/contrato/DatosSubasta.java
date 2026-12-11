package subastas.contrato;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Datos que el vendedor llena para publicar una subasta (columnas de la tabla {@code auctions}
 * más las imágenes de {@code auction_images}).
 *
 * @param titulo             título (3 a 150 caracteres)
 * @param descripcion        descripción (obligatoria: {@code description} es NOT NULL en el script)
 * @param idCategoria        categoría (tabla {@code categories})
 * @param condicion          {@code new}, {@code used} o {@code refurbished}
 * @param precioInicial      precio de salida
 * @param precioReserva      mínimo para vender (opcional, oculto a los postores)
 * @param precioCompraYa     precio para comprar al instante (opcional)
 * @param incrementoMinimo   cuánto debe superar cada puja a la anterior
 * @param minutosParaIniciar 0 = empieza ya; si no, queda programada
 * @param duracionMinutos    cuánto dura desde que empieza
 * @param imagenes           direcciones de las imágenes (0 a 5)
 */
public record DatosSubasta(
        String titulo,
        String descripcion,
        int idCategoria,
        String condicion,
        BigDecimal precioInicial,
        BigDecimal precioReserva,
        BigDecimal precioCompraYa,
        BigDecimal incrementoMinimo,
        int minutosParaIniciar,
        int duracionMinutos,
        List<String> imagenes) {

    private static final String TITULO = "titulo";
    private static final String DESCRIPCION = "descripcion";
    private static final String ID_CATEGORIA = "idCategoria";
    private static final String CONDICION = "condicion";
    private static final String PRECIO_INICIAL = "precioInicial";
    private static final String PRECIO_RESERVA = "precioReserva";
    private static final String PRECIO_COMPRA_YA = "precioCompraYa";
    private static final String INCREMENTO_MINIMO = "incrementoMinimo";
    private static final String MINUTOS_PARA_INICIAR = "minutosParaIniciar";
    private static final String DURACION_MINUTOS = "duracionMinutos";
    private static final String IMAGENES = "imagenes";

    public DatosSubasta {
        imagenes = imagenes == null ? List.of() : List.copyOf(imagenes);
    }

    /** Convierte los datos en parámetros de una {@link Solicitud}. */
    public Map<String, Object> aParametros() {
        Map<String, Object> mapa = new LinkedHashMap<>();
        mapa.put(TITULO, titulo);
        mapa.put(DESCRIPCION, descripcion);
        mapa.put(ID_CATEGORIA, idCategoria);
        mapa.put(CONDICION, condicion);
        mapa.put(PRECIO_INICIAL, precioInicial);
        mapa.put(PRECIO_RESERVA, precioReserva);
        mapa.put(PRECIO_COMPRA_YA, precioCompraYa);
        mapa.put(INCREMENTO_MINIMO, incrementoMinimo);
        mapa.put(MINUTOS_PARA_INICIAR, minutosParaIniciar);
        mapa.put(DURACION_MINUTOS, duracionMinutos);
        mapa.put(IMAGENES, imagenes);
        return mapa;
    }

    /** Reconstruye los datos a partir de los parámetros recibidos por el socket. */
    public static DatosSubasta desdeParametros(Map<String, Object> p) {
        List<String> imagenes = new ArrayList<>();
        if (p.get(IMAGENES) instanceof List<?> lista) {
            for (Object url : lista) {
                if (url != null && !url.toString().isBlank()) {
                    imagenes.add(url.toString().trim());
                }
            }
        }
        BigDecimal incremento = Parametros.decimalOpcional(p, INCREMENTO_MINIMO);
        return new DatosSubasta(
                Parametros.texto(p, TITULO),
                Parametros.texto(p, DESCRIPCION),
                Parametros.entero(p, ID_CATEGORIA),
                Parametros.texto(p, CONDICION),
                Parametros.decimal(p, PRECIO_INICIAL),
                Parametros.decimalOpcional(p, PRECIO_RESERVA),
                Parametros.decimalOpcional(p, PRECIO_COMPRA_YA),
                incremento == null ? BigDecimal.ONE : incremento,
                Parametros.entero(p, MINUTOS_PARA_INICIAR),
                Parametros.entero(p, DURACION_MINUTOS),
                imagenes);
    }
}
