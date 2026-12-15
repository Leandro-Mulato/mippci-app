#!/usr/bin/env python3
"""
Herramienta de línea de comandos en Python para consultar, respaldar y exportar
reportes operativos desde Supabase PostgreSQL (App MIPPCI v2.0).

Usa únicamente la biblioteca estándar de Python 3 (sin dependencias externas).
Lee las credenciales `SUPABASE_URL` y `SUPABASE_ANON_KEY` desde `.env`, variables
de entorno del sistema o argumentos explícitos de consola.

Ejemplos de uso:
    python scripts/exportar_reportes.py --resumen
    python scripts/exportar_reportes.py --csv --salida reportes_salida
    python scripts/exportar_reportes.py --respaldo --salida respaldos_json
"""

from __future__ import annotations

import argparse
import csv
import datetime as dt
import json
import os
import sys
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any


RAIZ_PROYECTO = Path(__file__).resolve().parent.parent


def cargar_archivo_env(ruta_env: Path) -> dict[str, str]:
    """Lee pares CLAVE=VALOR de un archivo `.env` ignorando comentarios y líneas vacías."""
    valores: dict[str, str] = {}
    if not ruta_env.exists():
        return valores

    for linea in ruta_env.read_text(encoding="utf-8").splitlines():
        limpia = linea.strip()
        if not limpia or limpia.startswith("#") or "=" not in limpia:
            continue
        clave, valor = limpia.split("=", 1)
        valores[clave.strip()] = valor.strip().strip('"').strip("'")
    return valores


def resolver_credenciales(url_arg: str | None, key_arg: str | None) -> tuple[str, str]:
    """Resuelve SUPABASE_URL y SUPABASE_ANON_KEY con prioridad: CLI > entorno > .env."""
    archivo_env = cargar_archivo_env(RAIZ_PROYECTO / ".env")
    url = (
        url_arg
        or os.environ.get("SUPABASE_URL")
        or archivo_env.get("SUPABASE_URL")
        or ""
    ).strip().rstrip("/")
    anon_key = (
        key_arg
        or os.environ.get("SUPABASE_ANON_KEY")
        or archivo_env.get("SUPABASE_ANON_KEY")
        or ""
    ).strip()

    if not url.startswith("https://") or len(anon_key) < 20:
        raise ValueError(
            "Credenciales de Supabase incompletas. Configure SUPABASE_URL y "
            "SUPABASE_ANON_KEY en el archivo .env o páselos mediante --url y --key."
        )
    return url, anon_key


def construir_cabeceras(anon_key: str) -> dict[str, str]:
    """Genera las cabeceras HTTP válidas tanto para claves JWT anon como sb_publishable_."""
    cabeceras = {
        "apikey": anon_key,
        "Accept": "application/json",
        "User-Agent": "MippciReportesCLI/2.0",
    }
    if not anon_key.startswith("sb_publishable_"):
        cabeceras["Authorization"] = f"Bearer {anon_key}"
    return cabeceras


def consultar_tabla(
    url_base: str,
    anon_key: str,
    tabla: str,
    consulta: str = "select=*",
    timeout: int = 15,
) -> list[dict[str, Any]]:
    """Ejecuta una lectura GET contra la API PostgREST de Supabase para una tabla dada."""
    endpoint = f"{url_base}/rest/v1/{tabla}?{consulta}"
    peticion = urllib.request.Request(
        endpoint,
        headers=construir_cabeceras(anon_key),
        method="GET",
    )
    try:
        with urllib.request.urlopen(peticion, timeout=timeout) as respuesta:
            datos = json.loads(respuesta.read().decode("utf-8"))
            return datos if isinstance(datos, list) else []
    except urllib.error.HTTPError as err:
        detalle = err.read().decode("utf-8", errors="replace")[:200]
        raise RuntimeError(f"Error HTTP {err.code} consultando '{tabla}': {detalle}") from err
    except urllib.error.URLError as err:
        raise RuntimeError(f"Sin conexión con Supabase ({err.reason})") from err


def formatear_ms(ms: Any) -> str:
    """Convierte una marca de tiempo en milisegundos a formato legible ISO local."""
    try:
        valor = int(ms)
        if valor <= 0:
            return ""
        return dt.datetime.fromtimestamp(valor / 1000.0).strftime("%Y-%m-%d %H:%M:%S")
    except (TypeError, ValueError, OSError):
        return ""


def descargar_paquete_operativo(url_base: str, anon_key: str) -> dict[str, list[dict[str, Any]]]:
    """Descarga todas las tablas operativas excluyendo el campo de contraseña de usuarios."""
    return {
        "pautas": consultar_tabla(url_base, anon_key, "pautas", "select=*&order=actualizado_en.desc"),
        "checklist_items": consultar_tabla(url_base, anon_key, "checklist_items", "select=*&eliminado=eq.false"),
        "reportes_falla": consultar_tabla(url_base, anon_key, "reportes_falla", "select=*&order=timestamp.desc"),
        "status_logs": consultar_tabla(url_base, anon_key, "status_logs", "select=*&order=timestamp.desc"),
        "usuarios": consultar_tabla(
            url_base,
            anon_key,
            "usuarios",
            "select=username,nombre,apellido,cedula,telefono,rol,actualizado_en,eliminado&order=username.asc",
        ),
        "rutas_cobertura": consultar_tabla(url_base, anon_key, "rutas_cobertura", "select=*"),
    }


def imprimir_resumen(datos: dict[str, list[dict[str, Any]]]) -> None:
    """Muestra un tablero resumido en consola con indicadores clave de transmisiones."""
    pautas = datos["pautas"]
    activas = [p for p in pautas if not p.get("eliminado") and p.get("estado") != "Finalizada"]
    en_vivo = [p for p in activas if p.get("estado") == "En Vivo"]
    finalizadas = [p for p in pautas if not p.get("eliminado") and p.get("estado") == "Finalizada"]
    personal_activo = [
        u for u in datos["usuarios"] if not u.get("eliminado") and u.get("rol") != "Pendiente"
    ]
    pendientes = [
        u for u in datos["usuarios"] if not u.get("eliminado") and u.get("rol") == "Pendiente"
    ]

    print("=" * 64)
    print(" RESUMEN OPERATIVO — MIPPCI TRANSMISIONES ESPECIALES (v2.0)")
    print("=" * 64)
    print(f" Pautas activas       : {len(activas)}")
    print(f" En Vivo actualmente  : {len(en_vivo)}")
    print(f" Pautas finalizadas   : {len(finalizadas)}")
    print(f" Total histórico      : {len(pautas)}")
    print(f" Incidencias técnicas : {len(datos['reportes_falla'])}")
    print(f" Eventos de auditoría : {len(datos['status_logs'])}")
    print(f" Personal activo      : {len(personal_activo)} (pendientes: {len(pendientes)})")
    print("=" * 64)

    if activas:
        print("\nPautas activas recientes:")
        for p in activas[:10]:
            print(
                f"  - [{p.get('estado', '')}] {p.get('titulo', '')} "
                f"| {p.get('fecha', '')} {p.get('hora', '')} | {p.get('ubicacion', '')}"
            )


def escribir_csv(ruta: Path, encabezados: list[str], filas: list[list[Any]]) -> None:
    """Guarda un archivo CSV con BOM UTF-8 compatible con Excel y LibreOffice Calc."""
    with ruta.open("w", encoding="utf-8-sig", newline="") as archivo:
        escritor = csv.writer(archivo)
        escritor.writerow(encabezados)
        escritor.writerows(filas)


def exportar_csvs(datos: dict[str, list[dict[str, Any]]], carpeta_salida: Path) -> list[Path]:
    """Exporta pautas, incidencias, auditoría y personal en archivos CSV separados."""
    carpeta_salida.mkdir(parents=True, exist_ok=True)
    generados: list[Path] = []

    ruta_pautas = carpeta_salida / "pautas.csv"
    escribir_csv(
        ruta_pautas,
        ["ID", "Titulo", "Fecha", "Hora", "Ubicacion", "Satelite", "Frecuencia", "Personal", "Estado", "Eliminado"],
        [
            [
                p.get("id", ""),
                p.get("titulo", ""),
                p.get("fecha", ""),
                p.get("hora", ""),
                p.get("ubicacion", ""),
                p.get("satelite_nombre", ""),
                p.get("satelite_frecuencia", ""),
                p.get("personal_asignado", ""),
                p.get("estado", ""),
                "Si" if p.get("eliminado") else "No",
            ]
            for p in datos["pautas"]
        ],
    )
    generados.append(ruta_pautas)

    ruta_incidencias = carpeta_salida / "incidencias.csv"
    escribir_csv(
        ruta_incidencias,
        ["ID", "FechaHora", "Pauta", "Usuario", "Comentario"],
        [
            [
                i.get("id", ""),
                formatear_ms(i.get("timestamp")),
                i.get("pauta_titulo", ""),
                i.get("usuario", ""),
                i.get("comentario", ""),
            ]
            for i in datos["reportes_falla"]
        ],
    )
    generados.append(ruta_incidencias)

    ruta_auditoria = carpeta_salida / "auditoria.csv"
    escribir_csv(
        ruta_auditoria,
        ["ID", "FechaHora", "Pauta", "EstadoAnterior", "EstadoNuevo", "Usuario"],
        [
            [
                m.get("id", ""),
                formatear_ms(m.get("timestamp")),
                m.get("pauta_titulo", ""),
                m.get("estado_anterior", ""),
                m.get("estado_nuevo", ""),
                m.get("usuario", ""),
            ]
            for m in datos["status_logs"]
        ],
    )
    generados.append(ruta_auditoria)

    ruta_personal = carpeta_salida / "personal.csv"
    escribir_csv(
        ruta_personal,
        ["Usuario", "Nombre", "Apellido", "Cedula", "Telefono", "Rol", "Eliminado"],
        [
            [
                u.get("username", ""),
                u.get("nombre", ""),
                u.get("apellido", ""),
                u.get("cedula", ""),
                u.get("telefono", ""),
                u.get("rol", ""),
                "Si" if u.get("eliminado") else "No",
            ]
            for u in datos["usuarios"]
        ],
    )
    generados.append(ruta_personal)

    return generados


def exportar_respaldo_json(datos: dict[str, list[dict[str, Any]]], carpeta_salida: Path) -> Path:
    """Crea un respaldo JSON fechado con todas las tablas operativas."""
    carpeta_salida.mkdir(parents=True, exist_ok=True)
    sello = dt.datetime.now().strftime("%Y%m%d_%H%M%S")
    destino = carpeta_salida / f"respaldo_mippci_{sello}.json"
    carga = {
        "generado_en": dt.datetime.now(dt.timezone.utc).isoformat(),
        "version_esquema": "2.0",
        "tablas": datos,
    }
    destino.write_text(json.dumps(carga, ensure_ascii=False, indent=2), encoding="utf-8")
    return destino


def construir_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="Consulta, respaldo JSON y exportación CSV desde Supabase para MIPPCI App v2.0."
    )
    parser.add_argument("--url", help="URL del proyecto Supabase (opcional si existe .env)")
    parser.add_argument("--key", help="Clave pública anon/publishable de Supabase")
    parser.add_argument("--resumen", action="store_true", help="Mostrar resumen operativo en consola")
    parser.add_argument("--csv", action="store_true", help="Exportar tablas a archivos CSV")
    parser.add_argument("--respaldo", action="store_true", help="Guardar respaldo completo en JSON")
    parser.add_argument(
        "--salida",
        default=str(RAIZ_PROYECTO / "reportes_salida"),
        help="Carpeta destino para archivos exportados (por defecto: reportes_salida/)",
    )
    return parser


def main(argv: list[str] | None = None) -> int:
    parser = construir_parser()
    args = parser.parse_args(argv)

    # Si no se especifica ninguna acción, mostrar el resumen operativo por defecto
    if not (args.resumen or args.csv or args.respaldo):
        args.resumen = True

    try:
        url_base, anon_key = resolver_credenciales(args.url, args.key)
        datos = descargar_paquete_operativo(url_base, anon_key)
    except (ValueError, RuntimeError) as err:
        print(f"[ERROR] {err}", file=sys.stderr)
        return 1

    carpeta = Path(args.salida)
    if args.resumen:
        imprimir_resumen(datos)
    if args.csv:
        archivos = exportar_csvs(datos, carpeta)
        print(f"\n[OK] CSV exportados en '{carpeta}':")
        for ruta in archivos:
            print(f"  - {ruta.name}")
    if args.respaldo:
        respaldo = exportar_respaldo_json(datos, carpeta)
        print(f"\n[OK] Respaldo JSON generado: {respaldo}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
