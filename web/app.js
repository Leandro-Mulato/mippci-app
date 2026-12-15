/**
 * ============================================================================
 * SALA DE CONTROL WEB — MIPPCI TRANSMISIONES ESPECIALES (v2.0)
 * ============================================================================
 * Cliente ligero en JavaScript (ES6+) que consulta en tiempo real la API REST
 * de Supabase (PostgREST) sin dependencias de compilación externas.
 *
 * Funciones principales:
 *  - Almacenamiento seguro en navegador (`localStorage`) de SUPABASE_URL y clave pública.
 *  - Lectura paralela de pautas, checklist, reportes de falla, auditoría, personal y rutas.
 *  - Refresco automático configurable cada 15 segundos.
 *  - Filtrado instantáneo por texto y estado, más exportación de tablas a formato CSV.
 */

(() => {
    "use strict";

    const CLAVE_STORAGE_URL = "mippci_web_supabase_url";
    const CLAVE_STORAGE_KEY = "mippci_web_supabase_key";
    // Intervalo predeterminado de sondeo contra PostgREST en sala de control (15 s)
    const INTERVALO_AUTO_MS = 15000;

    /** Estado global en memoria del tablero web. */
    const estado = {
        url: "",
        anonKey: "",
        autoActivo: true,
        temporizador: null,
        pestanaActiva: "activas",
        pautas: [],
        checklist: [],
        incidencias: [],
        movimientos: [],
        personal: [],
        rutas: []
    };

    /** Referencias a nodos del DOM. */
    const dom = {
        badgeConexion: document.getElementById("badge-conexion"),
        ultimaActualizacion: document.getElementById("ultima-actualizacion"),
        bannerAlerta: document.getElementById("banner-alerta"),
        btnRefrescar: document.getElementById("btn-refrescar"),
        btnAuto: document.getElementById("btn-auto"),
        btnExportarCsv: document.getElementById("btn-exportar-csv"),
        btnConfigurar: document.getElementById("btn-configurar"),
        inputBusqueda: document.getElementById("input-busqueda"),
        selectEstado: document.getElementById("select-estado"),

        kpiActivas: document.getElementById("kpi-activas"),
        kpiEnVivo: document.getElementById("kpi-en-vivo"),
        kpiFinalizadas: document.getElementById("kpi-finalizadas"),
        kpiIncidencias: document.getElementById("kpi-incidencias"),
        kpiPersonal: document.getElementById("kpi-personal"),
        kpiPendientes: document.getElementById("kpi-pendientes"),
        kpiChecklist: document.getElementById("kpi-checklist"),

        gridActivas: document.getElementById("grid-pautas-activas"),
        tbodyHistorial: document.getElementById("tbody-historial"),
        listaIncidencias: document.getElementById("lista-incidencias"),
        tbodyMovimientos: document.getElementById("tbody-movimientos"),
        tbodyPersonal: document.getElementById("tbody-personal"),
        rutaResumen: document.getElementById("ruta-cobertura-resumen"),

        modalConfig: document.getElementById("modal-config"),
        btnCerrarModal: document.getElementById("btn-cerrar-modal"),
        btnLimpiarConfig: document.getElementById("btn-limpiar-config"),
        formConfig: document.getElementById("form-config"),
        inputUrl: document.getElementById("input-supabase-url"),
        inputKey: document.getElementById("input-supabase-key")
    };

    // =========================================================================
    // UTILIDADES DE SEGURIDAD Y FORMATO
    // =========================================================================

    /** Escapa caracteres HTML para evitar inyección XSS al renderizar texto de la BD. */
    function escaparHtml(valor) {
        return String(valor ?? "")
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    /** Convierte una marca de tiempo en milisegundos a fecha/hora legible local. */
    function formatearTimestamp(ms) {
        const numero = Number(ms);
        if (!Number.isFinite(numero) || numero <= 0) return "Sin fecha";
        return new Date(numero).toLocaleString("es-VE", {
            year: "numeric",
            month: "2-digit",
            day: "2-digit",
            hour: "2-digit",
            minute: "2-digit"
        });
    }

    /** Devuelve la clase CSS del distintivo según el estado operativo de la pauta. */
    function claseEstadoPauta(estadoTexto) {
        const norm = String(estadoTexto || "").toLowerCase();
        if (norm === "en vivo") return "estado-en-vivo";
        if (norm === "finalizada") return "estado-finalizada";
        if (norm === "programada") return "estado-programada";
        return "estado-proceso";
    }

    /** Construye las cabeceras HTTP compatibles tanto con claves JWT anon como sb_publishable_. */
    function construirCabecerasSupabase(anonKey) {
        const headers = {
            apikey: anonKey,
            Accept: "application/json"
        };
        // Las claves modernas sb_publishable_ no deben enviarse como Bearer JWT
        if (!anonKey.startsWith("sb_publishable_")) {
            headers.Authorization = `Bearer ${anonKey}`;
        }
        return headers;
    }

    /** Consulta una tabla específica en Supabase PostgREST. */
    async function consultarTabla(tabla, parametros = "") {
        const base = estado.url.replace(/\/+$/, "");
        const endpoint = `${base}/rest/v1/${tabla}${parametros ? "?" + parametros : ""}`;
        const respuesta = await fetch(endpoint, {
            method: "GET",
            headers: construirCabecerasSupabase(estado.anonKey)
        });
        if (!respuesta.ok) {
            const detalle = await respuesta.text();
            throw new Error(`HTTP ${respuesta.status} en '${tabla}': ${detalle.slice(0, 140)}`);
        }
        return respuesta.json();
    }

    // =========================================================================
    // GESTIÓN DE ESTADO VISUAL Y CREDENCIALES
    // =========================================================================

    function actualizarBadgeConexion(texto, tipo) {
        dom.badgeConexion.textContent = texto;
        dom.badgeConexion.className = `status-pill pill-${tipo}`;
    }

    function mostrarBanner(mensaje, esError = false) {
        if (!mensaje) {
            dom.bannerAlerta.classList.add("hidden");
            dom.bannerAlerta.textContent = "";
            return;
        }
        dom.bannerAlerta.textContent = mensaje;
        dom.bannerAlerta.className = esError ? "alert-banner error" : "alert-banner";
    }

    function cargarCredencialesLocales() {
        estado.url = (localStorage.getItem(CLAVE_STORAGE_URL) || "").trim();
        estado.anonKey = (localStorage.getItem(CLAVE_STORAGE_KEY) || "").trim();
        dom.inputUrl.value = estado.url;
        dom.inputKey.value = estado.anonKey;
    }

    function tieneCredencialesValidas() {
        return estado.url.startsWith("https://") && estado.anonKey.length >= 20;
    }

    function abrirModalConfig() {
        dom.inputUrl.value = estado.url;
        dom.inputKey.value = estado.anonKey;
        dom.modalConfig.classList.remove("hidden");
    }

    function cerrarModalConfig() {
        dom.modalConfig.classList.add("hidden");
    }

    // =========================================================================
    // SINCRONIZACIÓN DE DATOS CON SUPABASE
    // =========================================================================

    async function cargarDatosDesdeSupabase() {
        if (!tieneCredencialesValidas()) {
            actualizarBadgeConexion("Sin configurar", "idle");
            mostrarBanner("Configure la URL y clave pública de Supabase para ver el monitoreo en tiempo real.");
            renderizarTodo();
            return;
        }

        actualizarBadgeConexion("Sincronizando...", "loading");

        try {
            // Nota de seguridad: en `usuarios` solo solicitamos columnas no sensibles (nunca `contrasena`)
            const [pautas, checklist, incidencias, movimientos, personal, rutas] = await Promise.all([
                consultarTabla("pautas", "select=*&order=actualizado_en.desc"),
                consultarTabla("checklist_items", "select=*&eliminado=eq.false"),
                consultarTabla("reportes_falla", "select=*&order=timestamp.desc"),
                consultarTabla("status_logs", "select=*&order=timestamp.desc&limit=200"),
                consultarTabla("usuarios", "select=username,nombre,apellido,cedula,telefono,rol,eliminado&order=username.asc"),
                consultarTabla("rutas_cobertura", "select=*")
            ]);

            estado.pautas = Array.isArray(pautas) ? pautas : [];
            estado.checklist = Array.isArray(checklist) ? checklist : [];
            estado.incidencias = Array.isArray(incidencias) ? incidencias : [];
            estado.movimientos = Array.isArray(movimientos) ? movimientos : [];
            estado.personal = Array.isArray(personal) ? personal : [];
            estado.rutas = Array.isArray(rutas) ? rutas : [];

            const horaActual = new Date().toLocaleTimeString("es-VE");
            dom.ultimaActualizacion.textContent = `Última lectura: ${horaActual}`;
            actualizarBadgeConexion("Conectado a Supabase", "ok");
            mostrarBanner("");
            renderizarTodo();
        } catch (error) {
            actualizarBadgeConexion("Error de conexión", "error");
            mostrarBanner(`No se pudo consultar Supabase: ${error.message}`, true);
        }
    }

    // =========================================================================
    // RENDERIZADO DE KPIS Y VISTAS
    // =========================================================================

    function calcularProgresoChecklistPorPauta(pautaId) {
        const items = estado.checklist.filter((item) => item.pauta_id === pautaId && !item.eliminado);
        const total = items.length;
        const cargados = items.filter((item) => Boolean(item.esta_cargado)).length;
        const porcentaje = total > 0 ? Math.round((cargados / total) * 100) : 0;
        return { total, cargados, porcentaje };
    }

    function obtenerFiltros() {
        return {
            texto: (dom.inputBusqueda.value || "").trim().toLowerCase(),
            estadoFiltro: dom.selectEstado.value || ""
        };
    }

    function coincidePautaConFiltros(pauta, texto, estadoFiltro) {
        if (estadoFiltro && pauta.estado !== estadoFiltro) return false;
        if (!texto) return true;
        const bloque = [
            pauta.titulo,
            pauta.ubicacion,
            pauta.satelite_nombre,
            pauta.satelite_frecuencia,
            pauta.personal_asignado,
            pauta.estado,
            pauta.fecha
        ]
            .join(" ")
            .toLowerCase();
        return bloque.includes(texto);
    }

    function renderizarKpis() {
        const activas = estado.pautas.filter((p) => !p.eliminado && p.estado !== "Finalizada");
        const enVivo = activas.filter((p) => p.estado === "En Vivo");
        const finalizadas = estado.pautas.filter((p) => !p.eliminado && p.estado === "Finalizada");
        const personalActivo = estado.personal.filter((u) => !u.eliminado && u.rol !== "Pendiente");
        const pendientes = estado.personal.filter((u) => !u.eliminado && u.rol === "Pendiente");

        const idsActivas = new Set(activas.map((p) => p.id));
        const itemsActivos = estado.checklist.filter((c) => !c.eliminado && idsActivas.has(c.pauta_id));
        const itemsCargados = itemsActivos.filter((c) => Boolean(c.esta_cargado)).length;
        const pctChecklist = itemsActivos.length > 0
            ? Math.round((itemsCargados / itemsActivos.length) * 100)
            : 0;

        dom.kpiActivas.textContent = String(activas.length);
        dom.kpiEnVivo.textContent = String(enVivo.length);
        dom.kpiFinalizadas.textContent = String(finalizadas.length);
        dom.kpiIncidencias.textContent = String(estado.incidencias.length);
        dom.kpiPersonal.textContent = String(personalActivo.length);
        dom.kpiPendientes.textContent = `${pendientes.length} solicitud(es) pendiente(s)`;
        dom.kpiChecklist.textContent = `${pctChecklist}%`;

        // Ruta táctica compartida en pie de página
        const rutaPrincipal = estado.rutas.find((r) => r.id === "ruta_principal") || estado.rutas[0];
        if (rutaPrincipal && rutaPrincipal.puntos_serializados) {
            const puntos = rutaPrincipal.puntos_serializados.split("||").filter(Boolean);
            dom.rutaResumen.textContent = `Ruta activa: ${puntos.join(" → ")}`;
        } else {
            dom.rutaResumen.textContent = "Ruta activa: Sin puntos registrados";
        }
    }

    function renderizarPautasActivas() {
        const { texto, estadoFiltro } = obtenerFiltros();
        const activas = estado.pautas.filter(
            (p) => !p.eliminado && p.estado !== "Finalizada" && coincidePautaConFiltros(p, texto, estadoFiltro)
        );

        if (activas.length === 0) {
            dom.gridActivas.innerHTML = `
                <div class="empty-state">
                    No hay pautas activas que coincidan con el filtro actual.
                </div>
            `;
            return;
        }

        dom.gridActivas.innerHTML = activas
            .map((pauta) => {
                const progreso = calcularProgresoChecklistPorPauta(pauta.id);
                const miembros = (pauta.personal_asignado || "")
                    .split(",")
                    .map((s) => s.trim())
                    .filter(Boolean);

                const chipsHtml = miembros.length > 0
                    ? miembros.map((m) => `<span class="chip">${escaparHtml(m)}</span>`).join("")
                    : `<span class="chip">Sin personal asignado</span>`;

                return `
                    <article class="pauta-card">
                        <div class="pauta-header">
                            <h3 class="pauta-title">${escaparHtml(pauta.titulo)}</h3>
                            <span class="estado-badge ${claseEstadoPauta(pauta.estado)}">
                                ${escaparHtml(pauta.estado)}
                            </span>
                        </div>
                        <div class="pauta-meta">
                            <div><strong>Fecha y Hora:</strong> ${escaparHtml(pauta.fecha)} • ${escaparHtml(pauta.hora)}</div>
                            <div><strong>Ubicación:</strong> ${escaparHtml(pauta.ubicacion)}</div>
                            <div><strong>Enlace Satelital:</strong> ${escaparHtml(pauta.satelite_nombre || "N/A")} (${escaparHtml(pauta.satelite_frecuencia || "—")} ${escaparHtml(pauta.satelite_polarizacion || "")})</div>
                        </div>
                        <div class="staff-chips">${chipsHtml}</div>
                        <div class="progress-block">
                            <div class="progress-header">
                                <span>Checklist de equipos</span>
                                <span>${progreso.cargados}/${progreso.total} (${progreso.porcentaje}%)</span>
                            </div>
                            <div class="progress-bar">
                                <div class="progress-fill" style="width: ${progreso.porcentaje}%"></div>
                            </div>
                        </div>
                    </article>
                `;
            })
            .join("");
    }

    function renderizarHistorial() {
        const { texto, estadoFiltro } = obtenerFiltros();
        const filtradas = estado.pautas.filter((p) => coincidePautaConFiltros(p, texto, estadoFiltro));

        if (filtradas.length === 0) {
            dom.tbodyHistorial.innerHTML = `
                <tr><td colspan="7" style="text-align:center;color:var(--text-secondary);">Sin pautas en el historial.</td></tr>
            `;
            return;
        }

        dom.tbodyHistorial.innerHTML = filtradas
            .map((p) => `
                <tr>
                    <td><strong>${escaparHtml(p.titulo)}</strong></td>
                    <td>${escaparHtml(p.fecha)} ${escaparHtml(p.hora)}</td>
                    <td>${escaparHtml(p.ubicacion)}</td>
                    <td>${escaparHtml(p.satelite_nombre || "—")}</td>
                    <td>${escaparHtml(p.personal_asignado || "Sin asignar")}</td>
                    <td><span class="estado-badge ${claseEstadoPauta(p.estado)}">${escaparHtml(p.estado)}</span></td>
                    <td>${p.eliminado ? "Archivada" : "Vigente"}</td>
                </tr>
            `)
            .join("");
    }

    function renderizarIncidencias() {
        const { texto } = obtenerFiltros();
        const filtradas = estado.incidencias.filter((inc) => {
            if (!texto) return true;
            return `${inc.pauta_titulo} ${inc.comentario} ${inc.usuario}`.toLowerCase().includes(texto);
        });

        if (filtradas.length === 0) {
            dom.listaIncidencias.innerHTML = `
                <div class="empty-state">No hay incidencias técnicas registradas con el filtro actual.</div>
            `;
            return;
        }

        dom.listaIncidencias.innerHTML = filtradas
            .map((inc) => `
                <article class="incident-card">
                    <div class="incident-top">
                        <strong>Pauta: ${escaparHtml(inc.pauta_titulo)}</strong>
                        <span>Reportado por: <strong>${escaparHtml(inc.usuario)}</strong> • ${formatearTimestamp(inc.timestamp)}</span>
                    </div>
                    <p class="incident-comment">${escaparHtml(inc.comentario)}</p>
                </article>
            `)
            .join("");
    }

    function renderizarMovimientos() {
        const { texto } = obtenerFiltros();
        const filtrados = estado.movimientos.filter((m) => {
            if (!texto) return true;
            return `${m.pauta_titulo} ${m.estado_anterior} ${m.estado_nuevo} ${m.usuario}`
                .toLowerCase()
                .includes(texto);
        });

        if (filtrados.length === 0) {
            dom.tbodyMovimientos.innerHTML = `
                <tr><td colspan="4" style="text-align:center;color:var(--text-secondary);">Sin movimientos de auditoría registrados.</td></tr>
            `;
            return;
        }

        dom.tbodyMovimientos.innerHTML = filtrados
            .map((m) => `
                <tr>
                    <td>${formatearTimestamp(m.timestamp)}</td>
                    <td><strong>${escaparHtml(m.pauta_titulo)}</strong></td>
                    <td>${escaparHtml(m.estado_anterior)} &rarr; <strong>${escaparHtml(m.estado_nuevo)}</strong></td>
                    <td>${escaparHtml(m.usuario)}</td>
                </tr>
            `)
            .join("");
    }

    function renderizarPersonal() {
        const { texto } = obtenerFiltros();
        const filtrados = estado.personal.filter((u) => {
            if (u.eliminado) return false;
            if (!texto) return true;
            return `${u.username} ${u.nombre} ${u.apellido} ${u.cedula} ${u.rol}`
                .toLowerCase()
                .includes(texto);
        });

        if (filtrados.length === 0) {
            dom.tbodyPersonal.innerHTML = `
                <tr><td colspan="6" style="text-align:center;color:var(--text-secondary);">Sin personal registrado.</td></tr>
            `;
            return;
        }

        dom.tbodyPersonal.innerHTML = filtrados
            .map((u) => `
                <tr>
                    <td><strong>${escaparHtml(u.username)}</strong></td>
                    <td>${escaparHtml(u.nombre)} ${escaparHtml(u.apellido)}</td>
                    <td>${escaparHtml(u.cedula)}</td>
                    <td>${escaparHtml(u.telefono)}</td>
                    <td>${escaparHtml(u.rol)}</td>
                    <td>${u.rol === "Pendiente" ? "Pendiente de aprobación" : "Activo"}</td>
                </tr>
            `)
            .join("");
    }

    function renderizarTodo() {
        renderizarKpis();
        renderizarPautasActivas();
        renderizarHistorial();
        renderizarIncidencias();
        renderizarMovimientos();
        renderizarPersonal();
    }

    // =========================================================================
    // EXPORTACIÓN A CSV DESDE EL NAVEGADOR
    // =========================================================================

    function escaparCeldaCsv(valor) {
        const texto = String(valor ?? "").replace(/"/g, '""');
        return `"${texto}"`;
    }

    function exportarVistaActualCsv() {
        let filas = [];
        let nombreArchivo = "mippci_reporte.csv";

        if (estado.pestanaActiva === "incidencias") {
            nombreArchivo = "mippci_incidencias.csv";
            filas.push(["Fecha", "Pauta", "Usuario", "Comentario"]);
            estado.incidencias.forEach((i) => {
                filas.push([formatearTimestamp(i.timestamp), i.pauta_titulo, i.usuario, i.comentario]);
            });
        } else if (estado.pestanaActiva === "movimientos") {
            nombreArchivo = "mippci_auditoria.csv";
            filas.push(["Fecha", "Pauta", "Estado Anterior", "Estado Nuevo", "Responsable"]);
            estado.movimientos.forEach((m) => {
                filas.push([formatearTimestamp(m.timestamp), m.pauta_titulo, m.estado_anterior, m.estado_nuevo, m.usuario]);
            });
        } else if (estado.pestanaActiva === "personal") {
            nombreArchivo = "mippci_personal.csv";
            filas.push(["Usuario", "Nombre", "Apellido", "Cedula", "Telefono", "Rol"]);
            estado.personal
                .filter((u) => !u.eliminado)
                .forEach((u) => {
                    filas.push([u.username, u.nombre, u.apellido, u.cedula, u.telefono, u.rol]);
                });
        } else {
            nombreArchivo = "mippci_pautas.csv";
            filas.push(["Titulo", "Fecha", "Hora", "Ubicacion", "Satelite", "Frecuencia", "Personal", "Estado", "Archivada"]);
            estado.pautas.forEach((p) => {
                filas.push([
                    p.titulo,
                    p.fecha,
                    p.hora,
                    p.ubicacion,
                    p.satelite_nombre,
                    p.satelite_frecuencia,
                    p.personal_asignado,
                    p.estado,
                    p.eliminado ? "Si" : "No"
                ]);
            });
        }

        const contenidoCsv = "\uFEFF" + filas.map((fila) => fila.map(escaparCeldaCsv).join(",")).join("\n");
        const blob = new Blob([contenidoCsv], { type: "text/csv;charset=utf-8;" });
        const enlace = document.createElement("a");
        enlace.href = URL.createObjectURL(blob);
        enlace.download = nombreArchivo;
        document.body.appendChild(enlace);
        enlace.click();
        document.body.removeChild(enlace);
        URL.revokeObjectURL(enlace.href);
    }

    // =========================================================================
    // MANEJO DE EVENTOS Y REFRESCO AUTOMÁTICO
    // =========================================================================

    function reiniciarAutoRefresco() {
        if (estado.temporizador) {
            clearInterval(estado.temporizador);
            estado.temporizador = null;
        }
        if (estado.autoActivo) {
            estado.temporizador = setInterval(cargarDatosDesdeSupabase, INTERVALO_AUTO_MS);
        }
    }

    function vincularEventos() {
        document.querySelectorAll(".tab").forEach((boton) => {
            boton.addEventListener("click", () => {
                const destino = boton.dataset.tab;
                estado.pestanaActiva = destino;

                document.querySelectorAll(".tab").forEach((b) => {
                    const activo = b === boton;
                    b.classList.toggle("active", activo);
                    b.setAttribute("aria-selected", String(activo));
                });

                document.querySelectorAll(".tab-panel").forEach((panel) => {
                    panel.classList.toggle("active", panel.id === `panel-${destino}`);
                });
            });
        });

        dom.inputBusqueda.addEventListener("input", renderizarTodo);
        dom.selectEstado.addEventListener("change", renderizarTodo);
        dom.btnRefrescar.addEventListener("click", cargarDatosDesdeSupabase);
        dom.btnExportarCsv.addEventListener("click", exportarVistaActualCsv);
        dom.btnConfigurar.addEventListener("click", abrirModalConfig);
        dom.btnCerrarModal.addEventListener("click", cerrarModalConfig);

        dom.btnAuto.addEventListener("click", () => {
            estado.autoActivo = !estado.autoActivo;
            dom.btnAuto.textContent = estado.autoActivo ? "Auto: ON" : "Auto: OFF";
            reiniciarAutoRefresco();
        });

        dom.formConfig.addEventListener("submit", (evento) => {
            evento.preventDefault();
            const url = dom.inputUrl.value.trim().replace(/\/+$/, "");
            const key = dom.inputKey.value.trim();
            localStorage.setItem(CLAVE_STORAGE_URL, url);
            localStorage.setItem(CLAVE_STORAGE_KEY, key);
            estado.url = url;
            estado.anonKey = key;
            cerrarModalConfig();
            cargarDatosDesdeSupabase();
        });

        dom.btnLimpiarConfig.addEventListener("click", () => {
            localStorage.removeItem(CLAVE_STORAGE_URL);
            localStorage.removeItem(CLAVE_STORAGE_KEY);
            estado.url = "";
            estado.anonKey = "";
            dom.inputUrl.value = "";
            dom.inputKey.value = "";
            cerrarModalConfig();
            cargarDatosDesdeSupabase();
        });

        dom.modalConfig.addEventListener("click", (evento) => {
            if (evento.target === dom.modalConfig) {
                cerrarModalConfig();
            }
        });
    }

    // Arranque inicial del tablero
    cargarCredencialesLocales();
    vincularEventos();
    cargarDatosDesdeSupabase();
    reiniciarAutoRefresco();
})();
