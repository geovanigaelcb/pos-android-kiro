package com.example.puntodeventa.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.puntodeventa.data.model.PAYMENT_METHOD_CASH_STORAGE_VALUE
import com.example.puntodeventa.data.model.UNPAID_SQL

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
        StockUnitEntity::class,             // version 7 — new
        PaymentEntity::class,               // version 8 — new
        OrderItemSupplyEntity::class,       // version 8 — new
        PromotionEntity::class,             // version 8 — new
        StockMoveEntity::class              // version 11 — new
    ],
    version = 11,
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

    // ── Version 8 accessors (new) ─────────────────────────────────────────────
    abstract fun promotionDao(): PromotionDao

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

        /**
         * v7 → v8: payments in parts, discounts, cancelled sales, costs and warnings. (specs 25, 26 and 27)
         * Every sale already paid gets one payment of its own date, so past totals stay the same. (spec 25, Req 4.1)
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE orders ADD COLUMN discount REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE orders ADD COLUMN discountNote TEXT")
                db.execSQL("ALTER TABLE orders ADD COLUMN service TEXT")
                db.execSQL("ALTER TABLE orders ADD COLUMN cancelReason TEXT")
                db.execSQL("ALTER TABLE orders ADD COLUMN cancelledAt INTEGER")
                db.execSQL("ALTER TABLE order_items ADD COLUMN discount REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE order_items ADD COLUMN cost REAL")
                db.execSQL("ALTER TABLE order_item_customizations ADD COLUMN optionId TEXT")
                db.execSQL("ALTER TABLE customization_options ADD COLUMN supplyId TEXT")
                db.execSQL("ALTER TABLE customization_options ADD COLUMN supplyAmount REAL NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE products ADD COLUMN cost REAL")
                db.execSQL("ALTER TABLE supplies ADD COLUMN minStock REAL")
                db.execSQL("ALTER TABLE supplies ADD COLUMN cost REAL")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS payments (id TEXT NOT NULL, orderId TEXT NOT NULL, amount REAL NOT NULL, " +
                        "method TEXT NOT NULL, timestamp INTEGER NOT NULL, PRIMARY KEY(id), " +
                        "FOREIGN KEY(orderId) REFERENCES orders(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payments_orderId ON payments (orderId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payments_timestamp ON payments (timestamp)")
                db.execSQL(
                    "INSERT INTO payments (id, orderId, amount, method, timestamp) " +
                        "SELECT 'v7-' || id, id, totalAmount, paymentMethod, timestamp FROM orders WHERE status NOT IN $UNPAID_SQL"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS order_item_supplies (orderItemId TEXT NOT NULL, supplyId TEXT NOT NULL, " +
                        "amount REAL NOT NULL, PRIMARY KEY(orderItemId, supplyId), " +
                        "FOREIGN KEY(orderItemId) REFERENCES order_items(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS promotions (id TEXT NOT NULL, name TEXT NOT NULL, kind TEXT NOT NULL, " +
                        "value REAL NOT NULL, buy INTEGER NOT NULL, pay INTEGER NOT NULL, scope TEXT NOT NULL, " +
                        "targetId TEXT, days TEXT NOT NULL, active INTEGER NOT NULL, PRIMARY KEY(id))"
                )
            }
        }

        /**
         * v8 → v9: products sold by parts and payments of a single product. (spec 30)
         * SQLite cannot turn `quantity` into a decimal, so the lines are copied to a new table with the same rowid,
         * which is the order they are shown in.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // With it on, dropping the old table would take the options of every sale with it.
                db.query("PRAGMA foreign_keys").use { check(!it.moveToFirst() || it.getInt(0) == 0) { "foreign_keys encendido" } }
                db.execSQL("ALTER TABLE products ADD COLUMN sellsParts INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE payments ADD COLUMN concept TEXT")
                db.execSQL(
                    "CREATE TABLE order_items_new (id TEXT NOT NULL, orderId TEXT NOT NULL, productId TEXT NOT NULL, " +
                        "productName TEXT NOT NULL, quantity REAL NOT NULL, basePrice REAL NOT NULL, totalPrice REAL NOT NULL, " +
                        "extraNotes TEXT, discount REAL NOT NULL DEFAULT 0, cost REAL, paid REAL NOT NULL DEFAULT 0, " +
                        "PRIMARY KEY(id), FOREIGN KEY(orderId) REFERENCES orders(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                val columns = "id, orderId, productId, productName, quantity, basePrice, totalPrice, extraNotes, discount, cost"
                db.execSQL("INSERT INTO order_items_new (rowid, $columns) SELECT rowid, $columns FROM order_items")
                db.execSQL("DROP TABLE order_items")
                db.execSQL("ALTER TABLE order_items_new RENAME TO order_items")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_order_items_orderId ON order_items (orderId)")
            }
        }

        /** v9 → v10: what one of each product is. (spec 31, Req 1.1) */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN givesAmount REAL")
                db.execSQL("ALTER TABLE products ADD COLUMN givesUnit TEXT")
            }
        }

        /** v10 → v11: rentals and the changes made by hand to the inventory. (spec 34) */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE products ADD COLUMN rentPer TEXT")
                db.execSQL("ALTER TABLE order_items ADD COLUMN rentUntil INTEGER")
                db.execSQL("ALTER TABLE order_items ADD COLUMN rentReturnedAt INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS stock_moves (id TEXT NOT NULL, supplyId TEXT NOT NULL, `change` REAL NOT NULL, " +
                        "reason TEXT, timestamp INTEGER NOT NULL, PRIMARY KEY(id), " +
                        "FOREIGN KEY(supplyId) REFERENCES supplies(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_stock_moves_supplyId ON stock_moves (supplyId)")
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
                        .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11) // preserves order history on upgrade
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
