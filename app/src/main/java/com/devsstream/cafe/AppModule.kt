package com.devsstream.cafe

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.devsstream.terminal.LegacyCardTerminal
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): CafeDatabase =
        Room.databaseBuilder(context, CafeDatabase::class.java, "cafe-pos.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    @Provides @Singleton fun fakeApi(): InMemoryFakeApi = InMemoryFakeApi()
    @Provides @Singleton fun terminal(): LegacyCardTerminal = LegacyCardTerminal()
    @Provides @Singleton fun cardPayment(terminal: LegacyCardTerminal) = CardPayment(terminal)

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE orders ADD COLUMN cardRef TEXT")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_orders_receiptNumber ON orders(receiptNumber)")
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE order_lines ADD COLUMN sizeName TEXT")
            db.execSQL("ALTER TABLE order_lines ADD COLUMN modifiersJson TEXT NOT NULL DEFAULT '{}'")
        }
    }
}
