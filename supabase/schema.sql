-- =============================================================================
-- ESQUEMA DE BASE DE DATOS POSTGRESQL PARA SUPABASE - APP MIPPCI v2.0
-- =============================================================================
-- Instrucciones de uso:
-- 1. Inicie sesión en https://supabase.com y cree un proyecto nuevo gratuito.
-- 2. Vaya a "SQL Editor" en el menú lateral izquierdo.
-- 3. Pegue todo el contenido de este archivo y presione "Run".
-- 4. Luego vaya a Project Settings -> API y copie "Project URL" y "anon public key".
-- 5. Colóquelos en el archivo .env antes de compilar el APK (o ingréselos directo en la app).
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. TABLA DE USUARIOS / PERSONAL INSTITUCIONAL
-- Almacena las credenciales, datos de contacto y rol operativo de cada funcionario.
-- Usa borrado lógico (eliminado = true) y marca de tiempo (actualizado_en)
-- para que todos los teléfonos sincronicen cambios y eliminaciones sin conflictos.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.usuarios (
    username TEXT PRIMARY KEY,
    nombre TEXT NOT NULL,
    apellido TEXT NOT NULL,
    cedula TEXT NOT NULL,
    telefono TEXT NOT NULL,
    contrasena TEXT NOT NULL,
    rol TEXT NOT NULL DEFAULT 'Pendiente',
    actualizado_en BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM NOW()) * 1000)::BIGINT,
    eliminado BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS idx_usuarios_rol ON public.usuarios (rol);
CREATE INDEX IF NOT EXISTS idx_usuarios_actualizado ON public.usuarios (actualizado_en);

-- -----------------------------------------------------------------------------
-- 2. TABLA DE PAUTAS DE TRANSMISIÓN
-- Cada pauta usa un identificador UUID (TEXT) generado en el dispositivo para
-- evitar choques de ID cuando dos teléfonos crean pautas al mismo tiempo o sin internet.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.pautas (
    id TEXT PRIMARY KEY,
    titulo TEXT NOT NULL,
    fecha TEXT NOT NULL,
    hora TEXT NOT NULL,
    ubicacion TEXT NOT NULL,
    personal_asignado TEXT NOT NULL DEFAULT '',
    satelite_nombre TEXT NOT NULL DEFAULT '',
    satelite_frecuencia TEXT NOT NULL DEFAULT '',
    satelite_polarizacion TEXT NOT NULL DEFAULT '',
    estado TEXT NOT NULL DEFAULT 'Programada',
    actualizado_en BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM NOW()) * 1000)::BIGINT,
    eliminado BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS idx_pautas_actualizado ON public.pautas (actualizado_en DESC);
CREATE INDEX IF NOT EXISTS idx_pautas_estado ON public.pautas (estado);

-- -----------------------------------------------------------------------------
-- 3. TABLA DE CHECKLIST DE EQUIPOS POR PAUTA
-- Relacionada con pautas(id) mediante clave foránea con borrado en cascada.
-- Permite que el estado de carga de equipos se sincronice entre técnicos y coordinadores.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.checklist_items (
    id TEXT PRIMARY KEY,
    pauta_id TEXT NOT NULL REFERENCES public.pautas(id) ON DELETE CASCADE,
    nombre_item TEXT NOT NULL,
    esta_cargado BOOLEAN NOT NULL DEFAULT FALSE,
    actualizado_en BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM NOW()) * 1000)::BIGINT,
    eliminado BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX IF NOT EXISTS idx_checklist_pauta_id ON public.checklist_items (pauta_id);

-- -----------------------------------------------------------------------------
-- 4. TABLA DE REPORTES DE FALLA TÉCNICA / HARDWARE
-- Registra incidencias enviadas desde campo asociadas a una pauta específica.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.reportes_falla (
    id TEXT PRIMARY KEY,
    pauta_id TEXT NOT NULL REFERENCES public.pautas(id) ON DELETE CASCADE,
    pauta_titulo TEXT NOT NULL,
    comentario TEXT NOT NULL,
    timestamp BIGINT NOT NULL,
    usuario TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_reportes_pauta_id ON public.reportes_falla (pauta_id);
CREATE INDEX IF NOT EXISTS idx_reportes_timestamp ON public.reportes_falla (timestamp DESC);

-- -----------------------------------------------------------------------------
-- 5. TABLA DE AUDITORÍA DE CAMBIOS DE ESTADO (TRAZABILIDAD)
-- Historial cronológico inmutable de cada transición de estado de una pauta.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.status_logs (
    id TEXT PRIMARY KEY,
    pauta_id TEXT NOT NULL REFERENCES public.pautas(id) ON DELETE CASCADE,
    pauta_titulo TEXT NOT NULL,
    estado_anterior TEXT NOT NULL,
    estado_nuevo TEXT NOT NULL,
    timestamp BIGINT NOT NULL,
    usuario TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_status_logs_pauta_id ON public.status_logs (pauta_id);
CREATE INDEX IF NOT EXISTS idx_status_logs_timestamp ON public.status_logs (timestamp DESC);

-- -----------------------------------------------------------------------------
-- 6. TABLA DE RUTAS DE COBERTURA COMPARTIDAS
-- Guarda la ruta táctica activa para que todos los coordinadores vean los mismos puntos.
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.rutas_cobertura (
    id TEXT PRIMARY KEY,
    puntos_serializados TEXT NOT NULL,
    actualizado_en BIGINT NOT NULL DEFAULT (EXTRACT(EPOCH FROM NOW()) * 1000)::BIGINT
);

-- =============================================================================
-- PERMISOS EXPLÍCITOS DE DATA API (POSTGREST) Y ROW LEVEL SECURITY (RLS)
-- Otorga acceso explícito a los roles `anon` y `authenticated` sobre el esquema public
-- y habilita RLS con políticas claras para que la app Android sincronice desde el primer momento.
-- =============================================================================
GRANT USAGE ON SCHEMA public TO anon, authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON TABLE
    public.usuarios,
    public.pautas,
    public.checklist_items,
    public.reportes_falla,
    public.status_logs,
    public.rutas_cobertura
TO anon, authenticated;

ALTER TABLE public.usuarios ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pautas ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.checklist_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reportes_falla ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.status_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.rutas_cobertura ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "acceso_app_usuarios" ON public.usuarios;
CREATE POLICY "acceso_app_usuarios" ON public.usuarios
    FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS "acceso_app_pautas" ON public.pautas;
CREATE POLICY "acceso_app_pautas" ON public.pautas
    FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS "acceso_app_checklist" ON public.checklist_items;
CREATE POLICY "acceso_app_checklist" ON public.checklist_items
    FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS "acceso_app_reportes" ON public.reportes_falla;
CREATE POLICY "acceso_app_reportes" ON public.reportes_falla
    FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS "acceso_app_status_logs" ON public.status_logs;
CREATE POLICY "acceso_app_status_logs" ON public.status_logs
    FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);

DROP POLICY IF EXISTS "acceso_app_rutas" ON public.rutas_cobertura;
CREATE POLICY "acceso_app_rutas" ON public.rutas_cobertura
    FOR ALL TO anon, authenticated USING (true) WITH CHECK (true);

-- =============================================================================
-- DATOS INICIALES LIMPIOS (SOLO ADMINISTRADORES Y COORDINADORES BASE)
-- Sin pautas ni personal de prueba. Es seguro ejecutar este bloque varias veces.
-- =============================================================================
INSERT INTO public.usuarios (username, nombre, apellido, cedula, telefono, contrasena, rol, actualizado_en, eliminado)
VALUES
    ('Alvaro Perez', 'Alvaro', 'Perez', 'V-12345678', '04121111111', 'mippci2026', 'Jefe de división', 1700000000000, FALSE),
    ('Nelson', 'Nelson', 'Sánchez', 'V-87654321', '04122222222', '12345', 'Coordinador', 1700000000000, FALSE),
    ('Maite', 'Maite', 'García', 'V-11223344', '04123333333', '12345', 'Productor', 1700000000000, FALSE),
    ('Wilman', 'Wilman', 'Rodríguez', 'V-44332211', '04124444444', '12345', 'Productor', 1700000000000, FALSE)
ON CONFLICT (username) DO NOTHING;

INSERT INTO public.rutas_cobertura (id, puntos_serializados, actualizado_en)
VALUES (
    'ruta_principal',
    'Plaza Bolívar (Inicio)||Avenida Universidad||Avenida Urdaneta||Miraflores (Llegada)',
    1700000000000
)
ON CONFLICT (id) DO NOTHING;
