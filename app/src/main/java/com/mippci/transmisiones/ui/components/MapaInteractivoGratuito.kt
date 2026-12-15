package com.mippci.transmisiones.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mippci.transmisiones.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.*

/**
 * Motor de descarga y caché en memoria para mosaicos (tiles 256x256) de mapas gratuitos.
 *
 * Funciona 100% en Kotlin nativo sin WebView, sin iframes y sin API Keys:
 * - "calles": OpenStreetMap estándar (con esquinas, avenidas y puntos en español) y respaldo Esri Street.
 * - "satelite": Esri World Imagery (imágenes satelitales reales de alta resolución).
 * - "terreno": Esri World Topo Map (relieve topográfico con sombreado y vialidad).
 */
private object TileMapLoader {
    private val clienteHttp = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    // Caché LRU en memoria para hasta 160 mosaicos descargados (desplazamiento fluido a 60 FPS)
    private val cacheTiles = LruCache<String, ImageBitmap>(160)

    /** Obtiene un mosaico ya cacheado si existe en memoria. */
    fun obtenerDeCache(clave: String): ImageBitmap? = cacheTiles.get(clave)

    /** Descarga un mosaico PNG/JPG desde el servidor gratuito correspondiente y lo guarda en caché. */
    suspend fun descargarTile(capa: String, z: Int, x: Int, y: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val clave = "$capa/$z/$x/$y"
        cacheTiles.get(clave)?.let { return@withContext it }

        val urls = when (capa) {
            "satelite" -> listOf(
                // Esri World Imagery usa orden {z}/{y}/{x} (gratuito y sin API Key)
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
            )
            "terreno" -> listOf(
                // Esri World Topo Map: relieve y vialidad sin API Key
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/$z/$y/$x",
                "https://tile.openstreetmap.org/$z/$x/$y.png"
            )
            else -> listOf(
                // OpenStreetMap estándar (gratuito, sin API Key y con detalle completo de Venezuela)
                "https://tile.openstreetmap.org/$z/$x/$y.png",
                // Respaldo gratuito Esri World Street Map
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x"
            )
        }

        for (url in urls) {
            try {
                val peticion = Request.Builder()
                    .url(url)
                    .header("User-Agent", "MippciTransmisionesApp/2.0 (Android)")
                    .get()
                    .build()

                clienteHttp.newCall(peticion).execute().use { respuesta ->
                    if (respuesta.isSuccessful) {
                        val bytes = respuesta.body?.bytes()
                        if (bytes != null && bytes.isNotEmpty()) {
                            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (bmp != null) {
                                val imageBitmap = bmp.asImageBitmap()
                                cacheTiles.put(clave, imageBitmap)
                                return@withContext imageBitmap
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Intenta con la siguiente URL de respaldo si está disponible
            }
        }
        null
    }
}

/**
 * Mapa interactivo 100% nativo en Jetpack Compose (sin WebView ni dependencias CDN).
 *
 * Permite:
 * - Arrastrar el mapa libremente en cualquier dirección.
 * - Acercar (+) y alejar (-) con botones dedicados y re-centrar en el marcador activo.
 * - Cambiar entre 3 capas gratuitas: Calles (Carto Voyager), Satélite (Esri) y Terreno (OpenTopoMap).
 * - Tocar cualquier punto del mapa para mover el pin y obtener sus coordenadas GPS exactas.
 * - Mostrar aviso claro si el dispositivo o emulador no tiene conexión a internet/DNS.
 */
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
    val scope = rememberCoroutineScope()

    // Centro actual de la cámara del mapa y nivel de zoom (entre 4 y 18)
    var centroLat by remember { mutableStateOf(latitud) }
    var centroLon by remember { mutableStateOf(longitud) }
    var zoom by remember { mutableStateOf(15) }
    var tamanoPx by remember { mutableStateOf(IntSize.Zero) }

    // Mapa reactivo de mosaicos descargados visibles en pantalla + bandera de error de red
    var tilesVisibles by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var sinInternetMapa by remember { mutableStateOf(false) }
    var cargandoTiles by remember { mutableStateOf(false) }

    val callbackTocarActual by rememberUpdatedState(onTocarMapa)

    // Cuando cambia la ubicación buscada desde afuera, centra la cámara en las nuevas coordenadas
    LaunchedEffect(latitud, longitud) {
        centroLat = latitud
        centroLon = longitud
    }

    // Tamaño en píxeles de cada mosaico en pantalla (ajustado para pantallas de alta densidad)
    val tileSizePx = 384f

    // Descarga en paralelo todos los mosaicos necesarios para cubrir el área visible actual
    LaunchedEffect(centroLat, centroLon, zoom, capaActiva, tamanoPx) {
        if (tamanoPx.width <= 0 || tamanoPx.height <= 0) return@LaunchedEffect

        val n = 1 shl zoom
        val cx = lonATileX(centroLon, zoom)
        val cy = latATileY(centroLat, zoom)

        val radioX = ceil((tamanoPx.width / 2f) / tileSizePx).toInt() + 1
        val radioY = ceil((tamanoPx.height / 2f) / tileSizePx).toInt() + 1

        val minTx = floor(cx).toInt() - radioX
        val maxTx = floor(cx).toInt() + radioX
        val minTy = (floor(cy).toInt() - radioY).coerceIn(0, n - 1)
        val maxTy = (floor(cy).toInt() + radioY).coerceIn(0, n - 1)

        val nuevosTiles = HashMap<String, ImageBitmap>()
        val faltantes = mutableListOf<Triple<String, Int, Int>>()

        for (txRaw in minTx..maxTx) {
            val tx = ((txRaw % n) + n) % n
            for (ty in minTy..maxTy) {
                val clave = "$capaActiva/$zoom/$tx/$ty"
                val enCache = TileMapLoader.obtenerDeCache(clave)
                if (enCache != null) {
                    nuevosTiles[clave] = enCache
                } else {
                    faltantes.add(Triple(clave, tx, ty))
                }
            }
        }

        if (nuevosTiles.isNotEmpty()) {
            tilesVisibles = tilesVisibles + nuevosTiles
            sinInternetMapa = false
        }

        if (faltantes.isNotEmpty()) {
            cargandoTiles = true
            var exitoAlguno = nuevosTiles.isNotEmpty()
            val descargados = mutableMapOf<String, ImageBitmap>()

            faltantes.forEach { (clave, tx, ty) ->
                scope.launch {
                    val img = TileMapLoader.descargarTile(capaActiva, zoom, tx, ty)
                    if (img != null) {
                        descargados[clave] = img
                        exitoAlguno = true
                        tilesVisibles = tilesVisibles + (clave to img)
                        sinInternetMapa = false
                    }
                    if (descargados.size == faltantes.size) {
                        cargandoTiles = false
                    }
                }
            }

            // Si tras un breve tiempo no se pudo cargar ningún mosaico, muestra aviso claro de red
            kotlinx.coroutines.delay(2500)
            cargandoTiles = false
            if (!exitoAlguno && descargados.isEmpty()) {
                sinInternetMapa = true
            }
        } else {
            cargandoTiles = false
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF111827))
            .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(20.dp))
            .onSizeChanged { tamanoPx = it }
            // Arrastrar con el dedo para desplazar el mapa suavemente
            .pointerInput(zoom) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val n = (1 shl zoom).toDouble()
                    val cx = lonATileX(centroLon, zoom) - (dragAmount.x / tileSizePx)
                    val cy = latATileY(centroLat, zoom) - (dragAmount.y / tileSizePx)
                    centroLon = tileXALon(cx, zoom).coerceIn(-180.0, 180.0)
                    centroLat = tileYALat(cy.coerceIn(0.0, n - 0.001), zoom).coerceIn(-85.0, 85.0)
                }
            }
            // Tocar un punto del mapa para mover el pin a esas coordenadas GPS
            .pointerInput(zoom, centroLat, centroLon, tamanoPx) {
                detectTapGestures { offset ->
                    if (tamanoPx.width <= 0 || tamanoPx.height <= 0) return@detectTapGestures
                    val dxTiles = (offset.x - tamanoPx.width / 2f) / tileSizePx
                    val dyTiles = (offset.y - tamanoPx.height / 2f) / tileSizePx
                    val nuevoTx = lonATileX(centroLon, zoom) + dxTiles
                    val nuevoTy = latATileY(centroLat, zoom) + dyTiles
                    val nuevaLat = tileYALat(nuevoTy, zoom).coerceIn(-85.0, 85.0)
                    val nuevaLon = tileXALon(nuevoTx, zoom).coerceIn(-180.0, 180.0)
                    callbackTocarActual?.invoke(nuevaLat, nuevaLon)
                }
            }
    ) {
        // Lienzo nativo de alto rendimiento que dibuja los mosaicos cartográficos y el pin rojo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val n = 1 shl zoom
            val cx = lonATileX(centroLon, zoom)
            val cy = latATileY(centroLat, zoom)
            val halfW = size.width / 2f
            val halfH = size.height / 2f

            val radioX = ceil(halfW / tileSizePx).toInt() + 1
            val radioY = ceil(halfH / tileSizePx).toInt() + 1

            val minTx = floor(cx).toInt() - radioX
            val maxTx = floor(cx).toInt() + radioX
            val minTy = (floor(cy).toInt() - radioY).coerceIn(0, n - 1)
            val maxTy = (floor(cy).toInt() + radioY).coerceIn(0, n - 1)

            // 1. Dibujar mosaicos cartográficos descargados
            for (txRaw in minTx..maxTx) {
                val tx = ((txRaw % n) + n) % n
                for (ty in minTy..maxTy) {
                    val clave = "$capaActiva/$zoom/$tx/$ty"
                    val img = tilesVisibles[clave]
                    val left = halfW + ((txRaw - cx) * tileSizePx).toFloat()
                    val top = halfH + ((ty - cy) * tileSizePx).toFloat()

                    if (img != null) {
                        drawImage(
                            image = img,
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(ceil(tileSizePx).toInt() + 1, ceil(tileSizePx).toInt() + 1)
                        )
                    } else {
                        // Cuadrícula sutil mientras carga el mosaico
                        drawLine(
                            color = Color(0xFF1F2937),
                            start = Offset(left, top),
                            end = Offset(left + tileSizePx, top),
                            strokeWidth = 1f
                        )
                        drawLine(
                            color = Color(0xFF1F2937),
                            start = Offset(left, top),
                            end = Offset(left, top + tileSizePx),
                            strokeWidth = 1f
                        )
                    }
                }
            }

            // 2. Dibujar marcador rojo del punto seleccionado
            val pinTx = lonATileX(longitud, zoom)
            val pinTy = latATileY(latitud, zoom)
            val pinX = halfW + ((pinTx - cx) * tileSizePx).toFloat()
            val pinY = halfH + ((pinTy - cy) * tileSizePx).toFloat()

            // Halo exterior semitransparente
            drawCircle(
                color = MippciRed.copy(alpha = 0.28f),
                radius = 28f,
                center = Offset(pinX, pinY)
            )
            // Borde blanco del pin
            drawCircle(
                color = Color.White,
                radius = 14f,
                center = Offset(pinX, pinY)
            )
            // Centro rojo vibrante del pin
            drawCircle(
                color = MippciRed,
                radius = 10f,
                center = Offset(pinX, pinY)
            )
        }

        // Etiqueta superior izquierda con nombre del sitio seleccionado
        Surface(
            color = SlateSurface.copy(alpha = 0.9f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = MippciRed, modifier = Modifier.size(14.dp))
                Text(
                    text = tituloPin,
                    color = TextLight,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
            }
        }

        // Selector superior derecho de capa cartográfica (Calles / Satélite / Terreno)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .background(SlateSurface.copy(alpha = 0.92f), RoundedCornerShape(24.dp))
                .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(24.dp))
                .padding(4.dp),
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
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (capaActiva == codigo) MippciLightBlue else Color.Transparent)
                ) {
                    Icon(icono, contentDescription = descripcion, tint = Color.White, modifier = Modifier.size(17.dp))
                }
            }
        }

        // Controles inferiores derechos: Zoom (+), Zoom (-) y Centrar en el pin
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .background(SlateSurface.copy(alpha = 0.92f), RoundedCornerShape(14.dp))
                .border(1.dp, SlateSurfaceVariant, RoundedCornerShape(14.dp))
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { if (zoom < 18) zoom++ },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Acercar", tint = TextLight, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = { if (zoom > 5) zoom-- },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Alejar", tint = TextLight, modifier = Modifier.size(18.dp))
            }
            IconButton(
                onClick = {
                    centroLat = latitud
                    centroLon = longitud
                    zoom = 15
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = "Centrar", tint = MippciAmber, modifier = Modifier.size(16.dp))
            }
        }

        // Atribución compacta obligatoria de OpenStreetMap / Esri
        Text(
            text = when (capaActiva) {
                "satelite" -> "© Esri World Imagery"
                "terreno" -> "© Esri World Topo"
                else -> "© OpenStreetMap"
            },
            color = TextMuted,
            fontSize = 9.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .background(SlateSurface.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )

        // Indicador discreto de descarga o aviso de falta de internet/DNS
        if (cargandoTiles && tilesVisibles.isEmpty()) {
            CircularProgressIndicator(
                color = MippciAmber,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center).size(32.dp)
            )
        } else if (sinInternetMapa) {
            Surface(
                color = SlateSurface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.align(Alignment.Center).padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.CloudOff, contentDescription = null, tint = MippciAmber, modifier = Modifier.size(28.dp))
                    Text(
                        text = "Sin conexión a internet para cargar el mapa",
                        color = TextLight,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Verifique Wi-Fi o DNS del dispositivo/emulador.",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

// =============================================================================
// FUNCIONES DE PROYECCIÓN WEB MERCATOR (EPSG:3857) PARA MOSAICOS 256x256
// =============================================================================

/** Convierte longitud geográfica (-180..180) en coordenada X de mosaico para el nivel `zoom`. */
private fun lonATileX(lon: Double, zoom: Int): Double =
    (lon + 180.0) / 360.0 * (1 shl zoom)

/** Convierte latitud geográfica (-85..85) en coordenada Y de mosaico para el nivel `zoom`. */
private fun latATileY(lat: Double, zoom: Int): Double {
    val rad = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
    return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * (1 shl zoom)
}

/** Convierte coordenada X de mosaico de vuelta a longitud geográfica. */
private fun tileXALon(x: Double, zoom: Int): Double =
    x / (1 shl zoom) * 360.0 - 180.0

/** Convierte coordenada Y de mosaico de vuelta a latitud geográfica. */
private fun tileYALat(y: Double, zoom: Int): Double {
    val n = PI - 2.0 * PI * y / (1 shl zoom)
    return Math.toDegrees(atan(sinh(n)))
}
