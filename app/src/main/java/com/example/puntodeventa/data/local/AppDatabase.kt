package com.example.puntodeventa.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.puntodeventa.data.model.PAYMENT_METHOD_CASH_STORAGE_VALUE

@Database(
    entities = [
        MenuItemEntity::class,              // version 1 — unchanged
        CategoryEntity::class,              // version 2 — new
        ProductEntity::class,               // version 2 — new
        CustomizationGroupEntity::class,    // version 2 — new
        CustomizationOptionEntity::class,   // version 2 — new
        OrderEntity::class,                 // version 3 — new
        OrderItemEntity::class,             // version 3 — new
        OrderItemCustomizationEntity::class, // version 3 — new
        SupplyEntity::class,                // version 7 — new
        ProductSupplyEntity::class,         // version 7 — new
        StockUnitEntity::class              // version 7 — new
    ],
    version = 7,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    // ── Version 1 accessors (unchanged) ──────────────────────────────────────
    abstract fun menuItemDao(): MenuItemDao

    // ── Version 2 accessors (new) ─────────────────────────────────────────────
    abstract fun categoryDao(): CategoryDao
    abstract fun productDao(): ProductDao
    abstract fun customizationGroupDao(): CustomizationGroupDao
    abstract fun customizationOptionDao(): CustomizationOptionDao

    // ── Version 3 accessors (new) ─────────────────────────────────────────────
    abstract fun orderDao(): OrderDao

    // ── Version 7 accessors (new) ─────────────────────────────────────────────
    abstract fun supplyDao(): SupplyDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** Callback that enables SQLite foreign-key enforcement on every connection. */
        private val foreignKeyCallback = object : Callback() {
            override fun onOpen(db: SupportSQLiteDatabase) {
                db.execSQL("PRAGMA foreign_keys = ON")
            }
        }

        /**
         * v4 → v5: adds `orders.paymentMethod` for the statistics payment breakdown. (Req 14.2)
         *
         * This is the first real migration in the project: every previous bump relied on
         * [androidx.room.RoomDatabase.Builder.fallbackToDestructiveMigration], which would wipe the
         * whole order history. Existing rows get the SQL default so they are reported as cash sales.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE orders ADD COLUMN paymentMethod TEXT NOT NULL " +
                        "DEFAULT '$PAYMENT_METHOD_CASH_STORAGE_VALUE'"
                )
            }
        }

        /** v5 → v6: adds the emoji of a category; the existing ones start without it. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN emoji TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v6 → v7: inventory. Only new tables, so nothing that already exists is touched. (spec 21, Req 5.1) */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS supplies (id TEXT NOT NULL, name TEXT NOT NULL, unit TEXT NOT NULL, " +
                        "stock REAL NOT NULL, productId TEXT, PRIMARY KEY(id), " +
                        "FOREIGN KEY(productId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_supplies_productId ON supplies (productId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS product_supplies (productId TEXT NOT NULL, supplyId TEXT NOT NULL, " +
                        "amount REAL NOT NULL, PRIMARY KEY(productId, supplyId), " +
                        "FOREIGN KEY(productId) REFERENCES products(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(supplyId) REFERENCES supplies(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS stock_units (id TEXT NOT NULL, name TEXT NOT NULL, baseUnit TEXT, " +
                        "amount REAL NOT NULL, PRIMARY KEY(id))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_product_supplies_supplyId ON product_supplies (supplyId)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            val existing = INSTANCE
            if (existing != null) return existing
            return synchronized(this) {
                val current = INSTANCE
                if (current != null) {
                    current
                } else {
                    val seeder = DatabaseSeeder()
                    val db = Room.databaseBuilder(
                        context.applicationContext,
                        AppDatabase::class.java,
                        "punto_de_venta_db"
                    )
                        .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7) // preserves order history on upgrade
                        // Only the very old, pre-sales schemas may be rebuilt. A later version without a
                        // migration fails loudly instead of erasing the order history.
                        .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3)
                        .addCallback(foreignKeyCallback)   // enables CASCADE at runtime
                        .build()
                    INSTANCE = db
                    // Seed after build: triggers onOpen (FK pragma) then seeds if empty.
                    // runBlocking is safe here because we are on a background/init thread
                    // and the DB is fully built before any DAO access.
                    kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                        seeder.seedIfEmpty(db)
                    }
                    db
                }
            }
        }
    }
}
