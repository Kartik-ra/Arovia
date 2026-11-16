package com.arovia.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "medicines")
data class Medicine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val strength: String = "",
    /** Dose exactly as written on the prescription, e.g. "1 tablet". Never auto-modified. */
    val dosage: String = "",
    /** Frequency text as written, e.g. "Twice daily". */
    val frequency: String = "",
    /** Comma separated HH:mm list. Empty = as-needed (no reminders). */
    val times: String = "",
    val startDate: Long,            // epoch day
    val endDate: Long? = null,      // epoch day, inclusive
    val foodInstruction: String = "", // "", "Before food", "After food", "With food"
    val notes: String = "",
    val imagePath: String? = null,
    val active: Boolean = true,
    val pillsRemaining: Int? = null,
    val refillThreshold: Int? = null,
)

@Entity(
    tableName = "dose_logs",
    indices = [Index(value = ["medicineId", "epochDay", "time"], unique = true)]
)
data class DoseLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val medicineId: Long,
    val epochDay: Long,
    val time: String,      // HH:mm scheduled time
    val status: String,    // TAKEN | SKIPPED
    val loggedAt: Long,    // epoch millis
)

@Entity(tableName = "food_entries")
data class FoodEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val mealType: String,      // Breakfast | Lunch | Dinner | Snacks
    val epochDay: Long,
    val timestamp: Long,
    val kcal: Float,
    val protein: Float,
    val carbs: Float,
    val fat: Float,
    val fiber: Float = 0f,
    val sugar: Float = 0f,
    val sodiumMg: Float = 0f,
    val portion: String = "",
    val source: String = "manual",   // photo | label | search | manual | ai-text
    val estimated: Boolean = false,
    val imagePath: String? = null,
)

@Entity(tableName = "water_logs")
data class WaterLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val ml: Int,
    val timestamp: Long,
)

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,   // user | model | error | emergency
    val text: String,
    val timestamp: Long,
)

@Entity(tableName = "manual_metrics")
data class ManualMetric(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,        // WEIGHT | BP | GLUCOSE | TEMP | SPO2 | HR
    val value: Double,
    val value2: Double? = null, // diastolic for BP
    val timestamp: Long,
)

@Dao
interface MedicineDao {
    @Query("SELECT * FROM medicines ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines")
    suspend fun getAll(): List<Medicine>

    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun get(id: Long): Medicine?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(m: Medicine): Long

    @Query("DELETE FROM medicines WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM medicines")
    suspend fun clear()
}

@Dao
interface DoseDao {
    @Query("SELECT * FROM dose_logs")
    fun observeAll(): Flow<List<DoseLog>>

    @Query("SELECT * FROM dose_logs WHERE medicineId = :id AND epochDay = :day AND time = :time LIMIT 1")
    suspend fun find(id: Long, day: Long, time: String): DoseLog?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(d: DoseLog)

    @Query("DELETE FROM dose_logs WHERE medicineId = :id AND epochDay = :day AND time = :time")
    suspend fun remove(id: Long, day: Long, time: String)

    @Query("DELETE FROM dose_logs WHERE medicineId = :id")
    suspend fun deleteForMedicine(id: Long)

    @Query("DELETE FROM dose_logs")
    suspend fun clear()
}

@Dao
interface FoodDao {
    @Query("SELECT * FROM food_entries ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<FoodEntry>>

    @Insert
    suspend fun insert(e: FoodEntry): Long

    @Update
    suspend fun update(e: FoodEntry)

    @Query("DELETE FROM food_entries WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM food_entries")
    suspend fun clear()
}

@Dao
interface WaterDao {
    @Query("SELECT * FROM water_logs ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<WaterLog>>

    @Insert
    suspend fun insert(w: WaterLog)

    @Query("DELETE FROM water_logs WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM water_logs")
    suspend fun clear()
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY id ASC")
    fun observeAll(): Flow<List<ChatMessage>>

    @Query("SELECT * FROM chat_messages ORDER BY id DESC LIMIT :n")
    suspend fun last(n: Int): List<ChatMessage>

    @Insert
    suspend fun insert(m: ChatMessage): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clear()
}

@Dao
interface ManualDao {
    @Query("SELECT * FROM manual_metrics ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<ManualMetric>>

    @Insert
    suspend fun insert(m: ManualMetric)

    @Query("DELETE FROM manual_metrics WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM manual_metrics")
    suspend fun clear()
}

@Database(
    entities = [Medicine::class, DoseLog::class, FoodEntry::class, WaterLog::class, ChatMessage::class, ManualMetric::class],
    version = 1,
    exportSchema = false
)
abstract class AroviaDb : RoomDatabase() {
    abstract fun medicines(): MedicineDao
    abstract fun doses(): DoseDao
    abstract fun food(): FoodDao
    abstract fun water(): WaterDao
    abstract fun chat(): ChatDao
    abstract fun manual(): ManualDao

    companion object {
        @Volatile private var inst: AroviaDb? = null
        fun get(ctx: Context): AroviaDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AroviaDb::class.java, "arovia.db")
                .fallbackToDestructiveMigration()
                .build().also { inst = it }
        }
    }
}
