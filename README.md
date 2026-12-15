# Aplicación Móvil Institucional — MIPPCI App (v2.0)

Este repositorio contiene el código fuente y el paquete ejecutable (`mippci-app-v2.0.apk`) de la aplicación móvil oficial para la gestión operativa, seguimiento y control de transmisiones y pautas comunicacionales del **Ministerio del Poder Popular para la Comunicación e Información (MIPPCI)**.

El sistema ha sido diseñado como una solución móvil integral bajo filosofía *Offline-First* para optimizar la coordinación en campo entre coordinadores y equipos técnicos. Permite la asignación de pautas en tiempo real, geolocalización interactiva en territorio, reporte de incidencias operativas y sincronización bidireccional automática con la nube al recuperar conectividad.

## Arquitectura Tecnológica

El proyecto está construido bajo una arquitectura móvil nativa moderna (MVVM) con persistencia local y sincronización remota en la nube, garantizando operación continua sin conexión y alta disponibilidad.

| Capa | Tecnologías | Despliegue / Motor |
| :--- | :--- | :--- |
| **Aplicación Móvil (Cliente)** | Kotlin, Java 11, Jetpack Compose, Material 3, Android SDK | Android 8.0+ (`mippci-app-v2.0.apk`) |
| **Persistencia Local (Offline)** | Room Database, SQLite, SharedPreferences (`SesionManager.java`) | Almacenamiento nativo en dispositivo |
| **Sincronización y Segundo Plano** | `SyncMergeEngine`, `PautaBackgroundSyncService`, Coroutines | Servicio nativo Android |
| **Backend y Base de Datos en Nube** | Supabase (PostgreSQL, PL/pgSQL, PostgREST, RLS) | Supabase Cloud (`supabase/schema.sql`, `supabase/funciones_auditoria.pgsql`) |
| **Geolocalización y Mapas** | `MapaInteractivoGratuito`, `GeocoderClient.java` | OpenStreetMap / Esri / Nominatim |
| **Sala de Control Web** | HTML5, CSS3, JavaScript (ES6+) | Monitor en vivo en `web/index.html` |
| **Automatización y Reportes** | Python 3, PowerShell, Bash | Scripts operativos en `scripts/` |

## Características Principales

### Módulo de Coordinación (`CoordinatorDashboard`)
- **Gestión de Pautas y Transmisiones:** Creación, edición, asignación y monitoreo de estado de coberturas y transmisiones en vivo.
- **Control y Reconfirmación:** Flujo de validación y reconfirmación operativa (`PantallaReconfirmacion`) para asegurar la asistencia y disponibilidad de equipos en territorio.
- **Historial y Auditoría:** Consulta consolidada del histórico de pautas ejecutadas (`HistorialPautasView`).

### Módulo Técnico y de Campo (`TechnicianFeed` / `TechnicianDetailScreen`)
- **Operación Offline-First:** Consulta y actualización de pautas asignadas directamente desde la base de datos local Room sin requerir conexión permanente a internet.
- **Geolocalización en Territorio:** Visualización de puntos de cobertura y geocodificación de ubicaciones mediante mapa interactivo gratuito (`MapaInteractivoGratuito`).
- **Reporte de Incidencias:** Registro estructurado de novedades técnicas o logísticas en sitio (`IncidenciaDialog`) con notificaciones locales (`NotificacionPautaHelper`).
- **Motor de Sincronización Inteligente:** Fusión y resolución automática de cambios locales y remotos (`SyncMergeEngine`) en segundo plano al detectar red Wi-Fi o datos móviles.

## Instalación y Configuración Local

Para compilar y ejecutar este proyecto en un entorno de desarrollo local, siga los siguientes pasos:

### 1. Configuración de la Base de Datos (Supabase)
1. Cree un nuevo proyecto en [Supabase](https://supabase.com/).
2. Abra el editor SQL (**SQL Editor**) en su panel de Supabase y ejecute el script ubicado en `supabase/schema.sql` para generar las tablas, relaciones y políticas de seguridad.
3. Obtenga la URL del proyecto (`SUPABASE_URL`) y la clave pública (`SUPABASE_ANON_KEY`) en **Project Settings > API**.

### 2. Configuración de la Aplicación Android (Kotlin / Jetpack Compose)
```bash
# Clonar el repositorio
git clone https://github.com/Leandro-Mulato/mippci-app.git
cd mippci-app

# Copiar el archivo de variables de entorno de ejemplo
cp .env.example .env
```
4. Complete las credenciales en el archivo `.env` (o en `local.properties` según la configuración de Gradle en `app/build.gradle.kts`).
5. Abra el proyecto en **Android Studio** (Jellyfish o superior), espere a que Gradle sincronice las dependencias (`gradle/libs.versions.toml`) y ejecute en un dispositivo físico o emulador con Android 8.0 (API 26) o superior.

### 3. Funciones PL/pgSQL, Sala de Control Web y Scripts Operativos
- **Triggers y funciones en Supabase:** Ejecute opcionalmente `supabase/funciones_auditoria.pgsql` en el **SQL Editor** para activar auditoría automática de cambios de estado, consistencia de timestamps y vistas operativas.
- **Sala de Control Web (`web/`):** Abra `web/index.html` en cualquier navegador moderno e ingrese la URL y clave pública de Supabase para monitorear pautas, checklist, incidencias y personal en tiempo real.
- **Reportes y respaldo en Python:** Ejecute `python scripts/exportar_reportes.py --resumen --csv --respaldo` para consultar indicadores y exportar reportes desde Supabase.
- **Compilación automatizada del APK:** Ejecute `.\scripts\compilar_apk.ps1` (Windows) o `./scripts/compilar_apk.sh` (Linux/macOS) para correr las pruebas unitarias en Kotlin y Java, compilar el APK y verificar su hash SHA-256.
