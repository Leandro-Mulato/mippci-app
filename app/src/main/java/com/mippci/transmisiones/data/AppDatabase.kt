package com.mippci.transmisiones.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Base de datos local SQLite administrada por Android Room (versión 3).
 *
 * Actúa como caché local "offline-first": todas las pantallas leen directamente de esta base
 * para funcionar incluso sin internet en zonas de cobertura satelital, mientras el motor de
 * sincronización replica los cambios hacia y desde PostgreSQL en Supabase.
 */
@Database(
    entities = [
        PautaEntity::class,
        ChecklistItemEntity::class,
        ReporteFallaEntity::class,
        StatusLogEntity::class,
        UserEntity::class,
        RutaCoberturaEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    /** Expone el DAO principal para operar sobre todas las tablas de la aplicación. */
    abstract fun pautaDao(): PautaDao

    companion object {
        /** Instancia única (Singleton) visible de forma segura entre hilos. */
        @Volatile
        private var INSTANCIA: AppDatabase? = null

        /**
         * Devuelve la instancia única de la base de datos local, creándola si aún no existe.
         * Si se actualiza desde una versión anterior (v1/v2 con IDs enteros), reconstruye el
         * esquema v3 limpiamente y vuelve a descargar los datos desde Supabase.
         */
        fun obtenerBaseDeDatos(context: Context): AppDatabase {
            return INSTANCIA ?: synchronized(this) {
                val nuevaInstancia = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "mippci_database_v3"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCIA = nuevaInstancia
                nuevaInstancia
            }
        }
    }
}
