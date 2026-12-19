package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "account_configs")
data class AccountConfigEntity(
    @PrimaryKey val accountKey: String,
    val rawType: String,
    val rawName: String,
    val displayAlias: String,
    val isCustomLocal: Boolean = false,
    val isEnabled: Boolean = true,
    val ringtoneUri: String? = null,
    val ringtoneTitle: String? = null
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val ringtoneUri: String? = null,
    val ringtoneTitle: String? = null
)

@Entity(
    tableName = "contact_categories",
    primaryKeys = ["contactLookupKey", "categoryId"]
)
data class ContactCategoryEntity(
    val contactLookupKey: String,
    val categoryId: Long
)

@Entity(tableName = "contact_overrides")
data class ContactOverrideEntity(
    @PrimaryKey val contactLookupKey: String,
    val individualRingtoneUri: String? = null,
    val individualRingtoneTitle: String? = null,
    val customAccountKey: String? = null
)

@Entity(tableName = "blocked_numbers")
data class BlockedNumberEntity(
    @PrimaryKey val normalizedNumber: String,
    val displayNumber: String,
    val reason: String = "Bloqueado",
    val blockedAt: Long = System.currentTimeMillis()
)

@Dao
interface InkPhoneDao {
    // Accounts
    @Query("SELECT * FROM account_configs ORDER BY displayAlias COLLATE NOCASE ASC")
    fun observeAccountConfigs(): Flow<List<AccountConfigEntity>>

    @Query("SELECT * FROM account_configs")
    suspend fun getAllAccountConfigs(): List<AccountConfigEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccountConfig(config: AccountConfigEntity)

    @Query("UPDATE account_configs SET isEnabled = :enabled WHERE accountKey = :accountKey")
    suspend fun setAccountEnabled(accountKey: String, enabled: Boolean)

    @Query("DELETE FROM account_configs WHERE accountKey = :accountKey")
    suspend fun deleteAccountConfig(accountKey: String)

    // Categories
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: CategoryEntity): Long

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    @Query("DELETE FROM contact_categories WHERE categoryId = :categoryId")
    suspend fun deleteContactLinksForCategory(categoryId: Long)

    // Contact-Category mapping
    @Query("SELECT * FROM contact_categories")
    fun observeContactCategories(): Flow<List<ContactCategoryEntity>>

    @Query("SELECT * FROM contact_categories")
    suspend fun getAllContactCategories(): List<ContactCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContactCategory(crossRef: ContactCategoryEntity)

    @Query("DELETE FROM contact_categories WHERE contactLookupKey = :lookupKey")
    suspend fun clearCategoriesForContact(lookupKey: String)

    // Contact overrides
    @Query("SELECT * FROM contact_overrides")
    fun observeContactOverrides(): Flow<List<ContactOverrideEntity>>

    @Query("SELECT * FROM contact_overrides")
    suspend fun getAllContactOverrides(): List<ContactOverrideEntity>

    @Query("SELECT * FROM contact_overrides WHERE contactLookupKey = :lookupKey")
    suspend fun getContactOverride(lookupKey: String): ContactOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContactOverride(override: ContactOverrideEntity)

    @Query("DELETE FROM contact_overrides WHERE contactLookupKey = :lookupKey")
    suspend fun deleteContactOverride(lookupKey: String)

    // Blocked numbers / Spam
    @Query("SELECT * FROM blocked_numbers ORDER BY blockedAt DESC")
    fun observeBlockedNumbers(): Flow<List<BlockedNumberEntity>>

    @Query("SELECT * FROM blocked_numbers")
    suspend fun getAllBlockedNumbers(): List<BlockedNumberEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM blocked_numbers WHERE normalizedNumber = :normalized)")
    suspend fun isBlocked(normalized: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBlockedNumber(entity: BlockedNumberEntity)

    @Query("DELETE FROM blocked_numbers WHERE normalizedNumber = :normalized")
    suspend fun deleteBlockedNumber(normalized: String)
}

@Database(
    entities = [
        AccountConfigEntity::class,
        CategoryEntity::class,
        ContactCategoryEntity::class,
        ContactOverrideEntity::class,
        BlockedNumberEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class InkPhoneDatabase : RoomDatabase() {
    abstract fun dao(): InkPhoneDao

    companion object {
        @Volatile
        private var INSTANCE: InkPhoneDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE account_configs ADD COLUMN isEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }

        fun getInstance(context: Context): InkPhoneDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    InkPhoneDatabase::class.java,
                    "docphone_metadata.db"
                ).addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
