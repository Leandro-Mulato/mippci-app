package com.mippci.transmisiones;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.mippci.transmisiones.data.FormateadorOperativo;
import com.mippci.transmisiones.data.GeocoderClient;
import com.mippci.transmisiones.data.SesionGuardada;
import com.mippci.transmisiones.data.SupabaseCredentials;
import com.mippci.transmisiones.data.UbicacionGeografica;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * Pruebas unitarias en Java para validar los módulos nativos de normalización operativa,
 * credenciales de Supabase, persistencia de sesión y catálogo geográfico local.
 */
public class FormateadorOperativoTest {

    @Test
    public void formatearNumeroWhatsApp_normalizaFormatosVenezolanos() {
        assertEquals("584121234567", FormateadorOperativo.formatearNumeroWhatsApp("0412-1234567"));
        assertEquals("584145556677", FormateadorOperativo.formatearNumeroWhatsApp("+58 414 555 6677"));
        assertEquals("584241112233", FormateadorOperativo.formatearNumeroWhatsApp("4241112233"));
        assertEquals("584263167968", FormateadorOperativo.formatearNumeroWhatsApp("04263167968"));
    }

    @Test
    public void estaUsuarioPautado_detectaCoincidenciaExactaSinFalsosPositivos() {
        String lista = "Leandro Mulato (Asistente de audio), Nelson Vite (Camarógrafo)";
        assertTrue(FormateadorOperativo.estaUsuarioPautado(lista, "Leandro Mulato"));
        assertTrue(FormateadorOperativo.estaUsuarioPautado(lista, "leandro mulato"));
        assertTrue(FormateadorOperativo.estaUsuarioPautado(lista, "Nelson Vite"));
        assertFalse(FormateadorOperativo.estaUsuarioPautado(lista, "Leandro"));
        assertFalse(FormateadorOperativo.estaUsuarioPautado(lista, "Administrador"));
    }

    @Test
    public void serializarYDeserializarPuntosRuta_conservaOrdenYLimpiaVacios() {
        List<String> entrada = Arrays.asList(" Plaza Bolívar ", "", "  ", "Miraflores");
        String serializado = FormateadorOperativo.serializarPuntosRuta(entrada);
        assertEquals("Plaza Bolívar||Miraflores", serializado);

        List<String> reconstruido = FormateadorOperativo.deserializarPuntosRuta(serializado);
        assertEquals(2, reconstruido.size());
        assertEquals("Plaza Bolívar", reconstruido.get(0));
        assertEquals("Miraflores", reconstruido.get(1));
    }

    @Test
    public void supabaseCredentials_validaURLyClaveCorrectamente() {
        SupabaseCredentials validas = new SupabaseCredentials(
                "https://mippci-demo.supabase.co/",
                "sb_publishable_clave_de_prueba_valida_12345"
        );
        assertTrue(validas.getEsValida());
        assertEquals("https://mippci-demo.supabase.co", validas.getUrlLimpia());

        SupabaseCredentials ejemplo = new SupabaseCredentials(
                "https://TU-PROYECTO.supabase.co",
                "TU_CLAVE_ANON_DE_SUPABASE"
        );
        assertFalse(ejemplo.getEsValida());
    }

    @Test
    public void geocoderClient_resuelveSitiosFrecuentesLocalesSinRed() {
        UbicacionGeografica miraflores = GeocoderClient.buscarEnCatalogoLocal("Palacio de Miraflores, Caracas");
        assertNotNull(miraflores);
        assertEquals("Palacio de Miraflores", miraflores.getNombre());

        UbicacionGeografica vacia = GeocoderClient.buscarEnCatalogoLocal("   ");
        assertNull(vacia);
    }

    @Test
    public void sesionGuardada_mantieneIgualdadPorValor() {
        SesionGuardada s1 = new SesionGuardada("Leandro Mulato", "Asistente de audio");
        SesionGuardada s2 = new SesionGuardada("Leandro Mulato", "Asistente de audio");
        assertEquals(s1, s2);
        assertEquals(s1.hashCode(), s2.hashCode());
    }
}
