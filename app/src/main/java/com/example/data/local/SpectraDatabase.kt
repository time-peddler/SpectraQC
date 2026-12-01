package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ReportMetaEntity::class,
        TemplateConfigEntity::class,
        FieldCandidateEntity::class,
        WorkOrderEntity::class,
        EquipmentEntity::class,
        ComponentPartEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(ElementMapConverter::class)
abstract class SpectraDatabase : RoomDatabase() {
    abstract fun inspectionDao(): InspectionDao

    companion object {
        @Volatile
        private var INSTANCE: SpectraDatabase? = null

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE component_parts ADD COLUMN ndElements TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `work_orders` (
                        `id` TEXT NOT NULL,
                        `orderNumber` TEXT NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `inspectorName` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_work_orders_orderNumber` ON `work_orders` (`orderNumber`)")
                db.execSQL("ALTER TABLE `equipments` ADD COLUMN `workOrderId` TEXT NOT NULL DEFAULT 'default_work_order'")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_equipments_workOrderId` ON `equipments` (`workOrderId`)")

                val hasExistingEquipments = db.query("SELECT COUNT(*) FROM equipments").use { cursor ->
                    cursor.moveToFirst() && cursor.getInt(0) > 0
                }
                if (hasExistingEquipments) {
                    val now = System.currentTimeMillis()
                    db.execSQL(
                        """
                        INSERT OR IGNORE INTO `work_orders` (`id`, `orderNumber`, `customerName`, `inspectorName`, `notes`, `createdAt`, `updatedAt`)
                        VALUES ('default_work_order', '历史默认工单', '', '', '系统升级自动归档的历史设备记录', $now, $now)
                        """.trimIndent()
                    )
                }
            }
        }

        fun getInstance(context: Context): SpectraDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpectraDatabase::class.java,
                    "spectra_qc_local.db"
                )
                    .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
