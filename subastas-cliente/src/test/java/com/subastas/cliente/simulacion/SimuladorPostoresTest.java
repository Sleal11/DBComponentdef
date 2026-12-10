package com.subastas.cliente.simulacion;

import com.subastas.cliente.ServidorDePrueba;
import com.subastas.cliente.red.ClienteSubastas;
import com.subastas.protocolo.ServicioSubastas;
import com.subastas.protocolo.modelo.EstadoSubasta;
import com.subastas.protocolo.modelo.NuevaSubasta;
import com.subastas.protocolo.modelo.Puja;
import com.subastas.protocolo.modelo.ResumenSubasta;
import com.subastas.protocolo.modelo.Usuario;
import com.subastas.servidor.negocio.SesionSubastas;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Postores automáticos compitiendo de verdad, por la red y con sesiones locales. */
class SimuladorPostoresTest {

    @TempDir
    Path carpeta;

    @Test
    void variosPostoresPorLaRedDejanLaSubastaConsistente() throws Exception {
        try (ServidorDePrueba servidor = new ServidorDePrueba(carpeta)) {
            competir(servidor, () -> ClienteSubastas.conectar("localhost", servidor.puerto()));
        }
    }

    @Test
    void elSimuladorSoloDependeDelContrato() throws Exception {
        // La misma clase funciona con sesiones locales: solo conoce ServicioSubastas.
        try (ServidorDePrueba servidor = new ServidorDePrueba(carpeta)) {
            competir(servidor, () -> new SesionSubastas(servidor.get().getMotor()));
        }
    }

    @Test
    void cantidadFueraDeRangoSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> new SimuladorPostores(() -> null, 0, 100, null));
        assertThrows(IllegalArgumentException.class, () -> new SimuladorPostores(() -> null, 51, 100, null));
    }

    @Test
    void elPresupuestoEstaEntreUnoComaCincoYCuatroVecesElPrecio() {
        ResumenSubasta s = new ResumenSubasta(1, "x", "v", 10_000, 100, 10_000, 0, null, 0, EstadoSubasta.ABIERTA, null);
        for (int i = 1; i <= 200; i++) {
            long p = SimuladorPostores.presupuesto(new Usuario(i, "postor" + i), s);
            assertTrue(p >= 15_000 && p <= 40_000, "presupuesto " + p);
        }
    }

    private static void competir(ServidorDePrueba servidor, Supplier<ServicioSubastas> fabrica) throws Exception {
        ServicioSubastas vendedor = fabrica.get();
        vendedor.iniciarSesion("vendedor");
        long id = vendedor.crearSubasta(new NuevaSubasta("Cuadro", "", 10_000, 500, 3600)).id();

        List<String> registro = Collections.synchronizedList(new ArrayList<>());
        SimuladorPostores sim = new SimuladorPostores(fabrica, 5, 40, registro::add);
        sim.iniciar();
        assertTrue(sim.estaActivo());
        long limite = System.currentTimeMillis() + 10_000;
        while (sim.getAceptadas() < 15 && System.currentTimeMillis() < limite) {
            Thread.sleep(50);
        }
        sim.detener();
        assertFalse(sim.estaActivo());
        sim.detener();   // dos veces no falla

        List<Puja> pujas = new ArrayList<>(vendedor.verSubasta(id).pujas());
        Collections.reverse(pujas);
        assertTrue(pujas.size() >= 15, "Hubo competencia: " + pujas.size() + " pujas");
        assertEquals(sim.getAceptadas(), pujas.size());
        for (int i = 1; i < pujas.size(); i++) {
            assertTrue(pujas.get(i).monto() >= pujas.get(i - 1).monto() + 500);
            assertFalse(pujas.get(i).postor().equals(pujas.get(i - 1).postor()));
            assertTrue(pujas.get(i).postor().startsWith("postor"));
        }
        assertTrue(registro.get(0).contains("5 postores"), registro::toString);
        assertTrue(registro.get(registro.size() - 1).startsWith("Simulador detenido"), registro::toString);
        vendedor.cerrarSesion();
    }
}
