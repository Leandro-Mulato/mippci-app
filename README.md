# MIPPCI App v2.0 — Control Sincronizado de Transmisiones Especiales

Aplicación Android (Kotlin + Jetpack Compose) para la **Dirección de Transmisiones Especiales del MIPPCI**, con arquitectura **Offline-First** respaldada por **Room (SQLite local)** y sincronización real en tiempo real entre múltiples APKs mediante **Supabase (PostgreSQL en la nube)**.

---

## ¿Cómo se sincronizan 2 o más APKs?

Todas las instalaciones del APK se conectan al mismo proyecto **Supabase (PostgreSQL)**:
- **Claves primarias UUID (`String`)**: dos teléfonos pueden crear pautas o reportes al mismo tiempo (incluso sin internet) sin colisiones de ID.
- **Borrado lógico y marcas de tiempo (`actualizado_en` + `eliminado`)**: si un coordinador elimina o edita una pauta o usuario en un teléfono, el cambio se propaga automáticamente a los demás APKs.
- **Sincronización completa de 6 tablas**: `usuarios`, `pautas`, `checklist_items`, `reportes_falla`, `status_logs` y `rutas_cobertura`.
- **Soporte Offline**: si un técnico pierde cobertura celular en campo, los cambios se guardan en SQLite local y se suben automáticamente al recuperar la conexión.

---

## Configuración rápida de Supabase (3 minutos)

1. Cree una cuenta gratuita en [https://supabase.com](https://supabase.com) y genere un proyecto nuevo.
2. En el panel izquierdo, abra **SQL Editor**, pegue el contenido completo de `supabase/schema.sql` y pulse **Run**.
   - Esto crea las 6 tablas relacionales con claves foráneas, índices, políticas de acceso y el usuario administrador único (`Alvaro Perez`).
3. Vaya a **Project Settings → API** y copie:
   - **Project URL** (ejemplo: `https://xxxxxx.supabase.co`)
   - **anon public key**
4. Tiene **dos formas** de conectar sus APKs:
   - **Opción A (Compilado en el APK — recomendado para desplegar a varios teléfonos):** pegue `SUPABASE_URL` y `SUPABASE_ANON_KEY` en el archivo `.env` y compile el APK con `./gradlew assembleDebug`. Todos los teléfonos instalados ya vendrán conectados sin tocar nada.
   - **Opción B (Directamente desde el teléfono sin recompilar):** instale el APK, toque la insignia **"Config. Nube"** en la pantalla de inicio de sesión, pegue la URL y la clave pública y presione **CONECTAR**.

---

## Usuario administrador inicial

A partir de esta única cuenta, el administrador crea al resto del personal y asigna sus roles directamente desde la pestaña **Personal**:

| Usuario | Rol | Contraseña inicial |
|---|---|---|
| `Alvaro Perez` | Jefe de división | `mippci2026` |

---

## Estructura del proyecto

- `supabase/schema.sql` — Esquema PostgreSQL completo listo para pegar en Supabase.
- `app/src/main/java/com/mippci/transmisiones/MainActivity.kt` — Punto de entrada y navegación por roles.
- `app/src/main/java/com/mippci/transmisiones/data/` — Capa de datos:
  - `MippciConstants.kt` — Roles, listas oficiales, usuarios base y utilidades.
  - `Entities.kt` — Entidades Room v3 y mapeo JSON para PostgreSQL.
  - `PautaDao.kt` — Consultas SQLite reactivas y de sincronización.
  - `AppDatabase.kt` — Configuración de la base local Room v3.
  - `SupabaseConfig.kt` — Lectura y persistencia de credenciales de Supabase.
  - `SupabaseSyncService.kt` — Cliente HTTP PostgREST (OkHttp + Moshi).
  - `SyncMergeEngine.kt` — Motor determinista de fusión bidireccional.
  - `PautaRepository.kt` — Orquestador offline-first y sincronización ordenada por claves foráneas.
- `app/src/main/java/com/mippci/transmisiones/ui/` — Capa de presentación en Jetpack Compose:
  - `viewmodel/MippciViewModel.kt` — Estado global y lógica de negocio.
  - `components/SyncComponents.kt` — Indicador de estado de nube y modal de conexión Supabase.
  - `screens/LoginScreen.kt` — Acceso, registro y recuperación vía WhatsApp.
  - `screens/CoordinatorDashboard.kt` — Panel de coordinación (5 pestañas).
  - `screens/CoordinatorDialogs.kt` — Diálogos de pautas, mapa, cuadrilla y convocatoria.
  - `screens/TechnicianFeed.kt` y `screens/TechnicianDetailScreen.kt` — Flujo de técnicos en campo.
  - `theme/` — Paleta de colores, tipografía y tema Material 3.
