-- =============================================================================
-- FUNCIONES PL/pgSQL, TRIGGERS Y VISTAS OPERATIVAS - APP MIPPCI v2.0
-- =============================================================================
-- Complementa a supabase/schema.sql agregando lógica del lado del servidor en
-- PostgreSQL (Supabase):
--   1. Control seguro de marcas de tiempo (actualizado_en) compatible con Offline-First.
--   2. Auditoría automática de cambios de estado realizados directamente en PostgreSQL.
--   3. Funciones RPC de resumen operativo y consulta por funcionario.
--   4. Función de depuración controlada de registros con borrado lógico antiguo.
--   5. Vista consolidada de tablero de transmisiones con security_invoker = true.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. FUNCIÓN TRIGGER: MANTENER CONSISTENCIA DE MARCA DE TIEMPO (MILISEGUNDOS)
-- Si una actualización manual desde SQL Editor o consola omite incrementar
-- `actualizado_en`, la función asigna la marca actual del servidor sin retroceder
-- nunca una marca más reciente proveniente de la sincronización móvil offline.
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.fn_actualizar_timestamp_ms()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    v_ahora_ms BIGINT;
BEGIN
    v_ahora_ms := (EXTRACT(EPOCH FROM clock_timestamp()) * 1000)::BIGINT;

    IF NEW.actualizado_en IS NULL OR NEW.actualizado_en <= OLD.actualizado_en THEN
        NEW.actualizado_en := GREATEST(OLD.actualizado_en + 1, v_ahora_ms);
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_usuarios_timestamp ON public.usuarios;
CREATE TRIGGER trg_usuarios_timestamp
    BEFORE UPDATE ON public.usuarios
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_actualizar_timestamp_ms();

DROP TRIGGER IF EXISTS trg_pautas_timestamp ON public.pautas;
CREATE TRIGGER trg_pautas_timestamp
    BEFORE UPDATE ON public.pautas
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_actualizar_timestamp_ms();

DROP TRIGGER IF EXISTS trg_checklist_timestamp ON public.checklist_items;
CREATE TRIGGER trg_checklist_timestamp
    BEFORE UPDATE ON public.checklist_items
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_actualizar_timestamp_ms();

DROP TRIGGER IF EXISTS trg_rutas_timestamp ON public.rutas_cobertura;
CREATE TRIGGER trg_rutas_timestamp
    BEFORE UPDATE ON public.rutas_cobertura
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_actualizar_timestamp_ms();

-- -----------------------------------------------------------------------------
-- 2. FUNCIÓN TRIGGER: AUDITORÍA AUTOMÁTICA DE CAMBIOS DE ESTADO EN PAUTAS
-- Garantiza trazabilidad en `public.status_logs` cuando el estado de una pauta
-- se modifica desde herramientas administrativas o scripts externos, evitando
-- duplicar el registro si la app móvil ya insertó el evento en los últimos 5 s.
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.fn_auditar_cambio_estado_pauta()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    v_ahora_ms BIGINT;
    v_existe_reciente BOOLEAN;
    v_log_id TEXT;
BEGIN
    IF NEW.estado IS DISTINCT FROM OLD.estado THEN
        v_ahora_ms := (EXTRACT(EPOCH FROM clock_timestamp()) * 1000)::BIGINT;

        SELECT EXISTS (
            SELECT 1
            FROM public.status_logs sl
            WHERE sl.pauta_id = NEW.id
              AND sl.estado_anterior = OLD.estado
              AND sl.estado_nuevo = NEW.estado
              AND ABS(sl.timestamp - v_ahora_ms) <= 5000
        ) INTO v_existe_reciente;

        IF NOT v_existe_reciente THEN
            v_log_id := 'pg-' || md5(NEW.id || '-' || v_ahora_ms::TEXT || '-' || NEW.estado);
            INSERT INTO public.status_logs (
                id,
                pauta_id,
                pauta_titulo,
                estado_anterior,
                estado_nuevo,
                timestamp,
                usuario
            )
            VALUES (
                v_log_id,
                NEW.id,
                NEW.titulo,
                OLD.estado,
                NEW.estado,
                v_ahora_ms,
                COALESCE(NULLIF(current_setting('request.jwt.claim.email', true), ''), 'Sistema PostgreSQL')
            )
            ON CONFLICT (id) DO NOTHING;
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_pautas_auditoria_estado ON public.pautas;
CREATE TRIGGER trg_pautas_auditoria_estado
    AFTER UPDATE OF estado ON public.pautas
    FOR EACH ROW
    EXECUTE FUNCTION public.fn_auditar_cambio_estado_pauta();

-- -----------------------------------------------------------------------------
-- 3. FUNCIÓN RPC: RESUMEN OPERATIVO DE TRANSMISIONES PARA SALA DE CONTROL
-- Devuelve indicadores consolidados en tiempo real sobre pautas activas,
-- incidencias reportadas, dotación de personal y avance de checklist técnico.
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.fn_resumen_operativo_pautas()
RETURNS TABLE (
    total_pautas_activas BIGINT,
    pautas_en_vivo BIGINT,
    pautas_programadas BIGINT,
    pautas_en_sitio BIGINT,
    pautas_finalizadas BIGINT,
    total_incidencias BIGINT,
    personal_activo BIGINT,
    solicitudes_pendientes BIGINT,
    porcentaje_checklist NUMERIC(5, 2)
)
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    v_items_totales BIGINT;
    v_items_cargados BIGINT;
BEGIN
    SELECT COUNT(*),
           COUNT(*) FILTER (WHERE esta_cargado = TRUE)
    INTO v_items_totales, v_items_cargados
    FROM public.checklist_items ci
    INNER JOIN public.pautas p ON p.id = ci.pauta_id
    WHERE ci.eliminado = FALSE
      AND p.eliminado = FALSE
      AND p.estado <> 'Finalizada';

    RETURN QUERY
    SELECT
        (SELECT COUNT(*) FROM public.pautas WHERE eliminado = FALSE AND estado <> 'Finalizada'),
        (SELECT COUNT(*) FROM public.pautas WHERE eliminado = FALSE AND estado = 'En Vivo'),
        (SELECT COUNT(*) FROM public.pautas WHERE eliminado = FALSE AND estado = 'Programada'),
        (SELECT COUNT(*) FROM public.pautas WHERE eliminado = FALSE AND estado IN ('En Camino', 'En Sitio', 'Instalando', 'Prueba Señal')),
        (SELECT COUNT(*) FROM public.pautas WHERE eliminado = FALSE AND estado = 'Finalizada'),
        (SELECT COUNT(*) FROM public.reportes_falla),
        (SELECT COUNT(*) FROM public.usuarios WHERE eliminado = FALSE AND rol <> 'Pendiente'),
        (SELECT COUNT(*) FROM public.usuarios WHERE eliminado = FALSE AND rol = 'Pendiente'),
        CASE
            WHEN v_items_totales = 0 THEN 0.00::NUMERIC(5, 2)
            ELSE ROUND((v_items_cargados::NUMERIC * 100.0) / v_items_totales::NUMERIC, 2)
        END;
END;
$$;

-- -----------------------------------------------------------------------------
-- 4. FUNCIÓN RPC: CONSULTAR HISTORIAL DE PAUTAS POR FUNCIONARIO
-- Evalúa con exactitud la lista separada por comas `personal_asignado`
-- (formato "Nombre Apellido (Rol)") para retornar todas las pautas donde
-- participó o está convocado un funcionario determinado.
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.fn_pautas_por_funcionario(p_username TEXT)
RETURNS TABLE (
    id TEXT,
    titulo TEXT,
    fecha TEXT,
    hora TEXT,
    ubicacion TEXT,
    estado TEXT,
    satelite_nombre TEXT,
    satelite_frecuencia TEXT,
    eliminado BOOLEAN,
    actualizado_en BIGINT
)
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    v_buscado TEXT;
BEGIN
    v_buscado := LOWER(TRIM(COALESCE(p_username, '')));
    IF v_buscado = '' THEN
        RETURN;
    END IF;

    RETURN QUERY
    SELECT
        p.id,
        p.titulo,
        p.fecha,
        p.hora,
        p.ubicacion,
        p.estado,
        p.satelite_nombre,
        p.satelite_frecuencia,
        p.eliminado,
        p.actualizado_en
    FROM public.pautas p
    WHERE EXISTS (
        SELECT 1
        FROM unnest(string_to_array(p.personal_asignado, ',')) AS miembro
        WHERE LOWER(TRIM(split_part(miembro, '(', 1))) = v_buscado
    )
    ORDER BY p.fecha DESC, p.hora DESC, p.actualizado_en DESC;
END;
$$;

-- -----------------------------------------------------------------------------
-- 5. FUNCIÓN DE MANTENIMIENTO: DEPURACIÓN SEGURA DE BORRADOS LÓGICOS ANTIGUOS
-- Elimina físicamente registros marcados con `eliminado = TRUE` cuya última
-- modificación supere los días de retención indicados (por defecto 90 días),
-- protegiendo siempre al usuario raíz `Administrador`.
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.fn_limpiar_registros_eliminados(p_dias_retencion INTEGER DEFAULT 90)
RETURNS TABLE (
    pautas_depuradas INTEGER,
    usuarios_depurados INTEGER
)
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    v_limite_ms BIGINT;
    v_pautas_borradas INTEGER := 0;
    v_usuarios_borrados INTEGER := 0;
BEGIN
    IF p_dias_retencion < 7 THEN
        RAISE EXCEPTION 'La retención mínima de seguridad es de 7 días (recibido: %)', p_dias_retencion;
    END IF;

    v_limite_ms := ((EXTRACT(EPOCH FROM NOW()) - (p_dias_retencion * 86400)) * 1000)::BIGINT;

    DELETE FROM public.pautas
    WHERE eliminado = TRUE
      AND actualizado_en < v_limite_ms;
    GET DIAGNOSTICS v_pautas_borradas = ROW_COUNT;

    DELETE FROM public.usuarios
    WHERE eliminado = TRUE
      AND username <> 'Administrador'
      AND actualizado_en < v_limite_ms;
    GET DIAGNOSTICS v_usuarios_borrados = ROW_COUNT;

    RETURN QUERY SELECT v_pautas_borradas, v_usuarios_borrados;
END;
$$;

-- -----------------------------------------------------------------------------
-- 6. VISTA CONSOLIDADA DE TABLERO DE TRANSMISIONES (SECURITY INVOKER)
-- Permite consultar en una sola lectura el estado de cada pauta junto al conteo
-- de equipos verificados en checklist y cantidad de incidencias reportadas.
-- -----------------------------------------------------------------------------
CREATE OR REPLACE VIEW public.vista_tablero_transmisiones
WITH (security_invoker = true) AS
SELECT
    p.id,
    p.titulo,
    p.fecha,
    p.hora,
    p.ubicacion,
    p.personal_asignado,
    p.satelite_nombre,
    p.satelite_frecuencia,
    p.satelite_polarizacion,
    p.estado,
    p.eliminado,
    p.actualizado_en,
    COALESCE(chk.equipos_totales, 0) AS equipos_totales,
    COALESCE(chk.equipos_cargados, 0) AS equipos_cargados,
    COALESCE(rep.total_incidencias, 0) AS total_incidencias
FROM public.pautas p
LEFT JOIN (
    SELECT
        pauta_id,
        COUNT(*) AS equipos_totales,
        COUNT(*) FILTER (WHERE esta_cargado = TRUE) AS equipos_cargados
    FROM public.checklist_items
    WHERE eliminado = FALSE
    GROUP BY pauta_id
) chk ON chk.pauta_id = p.id
LEFT JOIN (
    SELECT
        pauta_id,
        COUNT(*) AS total_incidencias
    FROM public.reportes_falla
    GROUP BY pauta_id
) rep ON rep.pauta_id = p.id;

-- Permisos de ejecución y lectura para la API REST de Supabase
GRANT EXECUTE ON FUNCTION public.fn_resumen_operativo_pautas() TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.fn_pautas_por_funcionario(TEXT) TO anon, authenticated;
GRANT SELECT ON public.vista_tablero_transmisiones TO anon, authenticated;
