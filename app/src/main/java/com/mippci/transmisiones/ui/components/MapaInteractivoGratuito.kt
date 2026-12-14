package com.mippci.transmisiones.ui.components

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Satellite
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mippci.transmisiones.ui.theme.MippciLightBlue
import com.mippci.transmisiones.ui.theme.SlateSurface
import com.mippci.transmisiones.ui.theme.SlateSurfaceVariant

/**
 * Mapa interactivo 100% gratuito sin necesidad de API Key ni iframe de Google Maps.
 *
 * Utiliza Leaflet.js dentro de un WebView con 3 capas profesionales intercambiables:
 * - "calles" (Estándar): CartoDB Voyager (estilo limpio y moderno similar a Google Maps).
 * - "satelite" (Satélite): Esri World Imagery + capa de etiquetas viales.
 * - "terreno" (Relieve): OpenTopoMap con curvas de nivel y topografía.
 *
 * Soporta zoom multitáctil, desplazamiento fluido, marcador interactivo con ventana emergente
 * y selección directa de coordenadas al tocar cualquier punto del mapa.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MapaInteractivoGratuito(
    latitud: Double,
    longitud: Double,
    tituloPin: String,
    capaActiva: String,
    onCambiarCapa: (String) -> Unit,
    onTocarMapa: ((Double, Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // Referencia estable al WebView para invocar funciones JS sin recargar toda la página
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var paginaLista by remember { mutableStateOf(false) }

    // Mantiene actualizado el callback de toque sobre el mapa para el puente JavaScript -> Kotlin
    val callbackTocarActual by rememberUpdatedState(onTocarMapa)

    // Actualiza la posición del marcador y la cámara suavemente cuando cambian las coordenadas
    LaunchedEffect(latitud, longitud, tituloPin, paginaLista) {
        if (paginaLista) {
            val tituloEscapado = escaparParaJs(tituloPin)
            webViewRef?.evaluateJavascript(
                "window.actualizarUbicacion($latitud, $longitud, '$tituloEscapado');",
                null
            )
        }
    }

    // Cambia la capa cartográfica (calles / satelite / terreno) sin perder el zoom ni el marcador
    LaunchedEffect(capaActiva, paginaLista) {
        if (paginaLista) {
            webViewRef?.evaluateJavascript(
                "window.cambiarCapa('$capaActiva');",
                null
            )
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0F172A))
            .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(20.dp))
    ) {
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    webChromeClient = WebChromeClient()

                    // Puente JavaScript para notificar a Compose cuando el usuario toca el mapa
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onMapaTocado(lat: Double, lon: Double) {
                                post { callbackTocarActual?.invoke(lat, lon) }
                            }
                        },
                        "AndroidMapa"
                    )

                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            paginaLista = true
                        }
                    }

                    // Carga el documento Leaflet con base URL HTTPS para permitir tiles externos sin bloqueo CORS
                    val htmlInicial = construirHtmlLeaflet(
                        latInicial = latitud,
                        lonInicial = longitud,
                        tituloInicial = escaparParaJs(tituloPin),
                        capaInicial = capaActiva
                    )
                    loadDataWithBaseURL(
                        "https://mippci.transmisiones.local/",
                        htmlInicial,
                        "text/html",
                        "UTF-8",
                        null
                    )
                    webViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Selector flotante de capa cartográfica (Estándar / Satélite / Terreno)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .background(SlateSurface.copy(alpha = 0.92f), RoundedCornerShape(20.dp))
                .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(20.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple("calles", Icons.Default.Map, "Calles"),
                Triple("satelite", Icons.Default.Satellite, "Satélite"),
                Triple("terreno", Icons.Default.Terrain, "Terreno")
            ).forEach { (codigo, icono, descripcion) ->
                IconButton(
                    onClick = { onCambiarCapa(codigo) },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (capaActiva == codigo) MippciLightBlue else Color.Transparent)
                ) {
                    Icon(
                        imageVector = icono,
                        contentDescription = descripcion,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** Escapa comillas y saltos de línea para inyectar texto de forma segura en llamadas JavaScript. */
private fun escaparParaJs(texto: String): String {
    return texto
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\n", " ")
        .replace("\r", "")
}

/**
 * Genera el HTML autocontenido con Leaflet 1.9.4 y las capas gratuitas Carto Voyager,
 * Esri World Imagery (Satélite) y OpenTopoMap (Terreno).
 */
private fun construirHtmlLeaflet(
    latInicial: Double,
    lonInicial: Double,
    tituloInicial: String,
    capaInicial: String
): String = """
<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
  <style>
    html, body, #mapa {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      background: #0f172a;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
    }
    .leaflet-control-attribution {
      font-size: 9px !important;
      background: rgba(15, 23, 42, 0.72) !important;
      color: #cbd5e1 !important;
    }
    .leaflet-control-attribution a { color: #60a5fa !important; }
  </style>
</head>
<body>
  <div id="mapa"></div>
  <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
  <script>
    // Inicialización del mapa Leaflet centrado en las coordenadas iniciales
    const mapa = L.map('mapa', {
      zoomControl: true,
      attributionControl: true
    }).setView([$latInicial, $lonInicial], 15);

    // Capa 1: Calles estilo moderno (CartoDB Voyager, gratuito y similar a Google Maps)
    const capaCalles = L.tileLayer(
      'https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png',
      { maxZoom: 20, subdomains: 'abcd', attribution: '&copy; OpenStreetMap &copy; CARTO' }
    );

    // Capa 2: Satélite real de alta resolución (Esri World Imagery + etiquetas)
    const capaSatelite = L.layerGroup([
      L.tileLayer(
        'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{x}/{y}',
        { maxZoom: 19, attribution: '&copy; Esri World Imagery' }
      ),
      L.tileLayer(
        'https://{s}.basemaps.cartocdn.com/rastertiles/voyager_only_labels/{z}/{x}/{y}{r}.png',
        { maxZoom: 20, subdomains: 'abcd', opacity: 0.9 }
      )
    ]);

    // Capa 3: Terreno / Topográfico gratuito (OpenTopoMap)
    const capaTerreno = L.tileLayer(
      'https://{s}.tile.opentopomap.org/{z}/{x}/{y}.png',
      { maxZoom: 17, attribution: '&copy; OpenTopoMap (CC-BY-SA)' }
    );

    const capas = { calles: capaCalles, satelite: capaSatelite, terreno: capaTerreno };
    let capaActual = capas['$capaInicial'] || capaCalles;
    capaActual.addTo(mapa);

    // Marcador principal interactivo
    const marcador = L.marker([$latInicial, $lonInicial]).addTo(mapa);
    marcador.bindPopup('<b>$tituloInicial</b>').openPopup();

    // Permite mover el pin tocando cualquier punto del mapa y notifica a la app Android
    mapa.on('click', function(e) {
      const lat = Number(e.latlng.lat.toFixed(5));
      const lon = Number(e.latlng.lng.toFixed(5));
      marcador.setLatLng([lat, lon]);
      marcador.bindPopup('<b>Punto seleccionado</b><br/>GPS: ' + lat + ', ' + lon).openPopup();
      if (window.AndroidMapa && window.AndroidMapa.onMapaTocado) {
        window.AndroidMapa.onMapaTocado(lat, lon);
      }
    });

    // Función invocada desde Kotlin para mover el mapa tras buscar una dirección
    window.actualizarUbicacion = function(lat, lon, titulo) {
      marcador.setLatLng([lat, lon]);
      marcador.bindPopup('<b>' + titulo + '</b><br/>GPS: ' + lat.toFixed(5) + ', ' + lon.toFixed(5)).openPopup();
      mapa.flyTo([lat, lon], 16, { duration: 0.7 });
    };

    // Función invocada desde Kotlin para alternar entre Calles, Satélite y Terreno
    window.cambiarCapa = function(codigo) {
      if (!capas[codigo] || capas[codigo] === capaActual) return;
      mapa.removeLayer(capaActual);
      capaActual = capas[codigo];
      capaActual.addTo(mapa);
    };
  </script>
</body>
</html>
""".trimIndent()
