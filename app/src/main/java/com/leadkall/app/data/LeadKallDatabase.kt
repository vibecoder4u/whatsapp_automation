package com.leadkall.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import com.leadkall.app.security.DatabaseKeyManager

@Entity(
    tableName = "customers",
    indices = [Index(value = ["normalizedPhone"], unique = true), Index("updatedAt")]
)
data class CustomerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val normalizedPhone: String,
    val source: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val lastContactAt: Long
)

@Entity(
    tableName = "activity_events",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("customerId"), Index("occurredAt"), Index("source")]
)
data class ActivityEventEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val type: String,
    val title: String,
    val details: String,
    val source: String,
    val occurredAt: Long
)

@Entity(
    tableName = "follow_up_tasks",
    foreignKeys = [
        ForeignKey(
            entity = CustomerEntity::class,
            parentColumns = ["id"],
            childColumns = ["customerId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("customerId"), Index("dueAt"), Index("status")]
)
data class FollowUpTaskEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val title: String,
    val details: String,
    val dueAt: Long,
    val status: String,
    val createdAt: Long,
    val completedAt: Long? = null,
    val notifiedAt: Long? = null
)

@Entity(tableName = "automation_settings")
data class AutomationSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val missedCallFollowUpEnabled: Boolean = true,
    val followUpDelayMinutes: Int = 120
)

data class DashboardStats(
    val newLeads: Int,
    val missedCalls: Int,
    val pendingFollowUps: Int,
    val bookings: Int
)

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE normalizedPhone = :normalizedPhone LIMIT 1")
    suspend fun findByNormalizedPhone(normalizedPhone: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(customer: CustomerEntity)

    @Update
    suspend fun update(customer: CustomerEntity)

    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM customers WHERE createdAt >= :dayStart) AS newLeads,
            (SELECT COUNT(*) FROM activity_events
                WHERE type = 'MISSED_CALL' AND source = 'ANDROID' AND occurredAt >= :dayStart) AS missedCalls,
            (SELECT COUNT(*) FROM follow_up_tasks WHERE status = 'PENDING') AS pendingFollowUps,
            (SELECT COUNT(*) FROM activity_events
                WHERE type = 'BOOKING_MARKED' AND occurredAt >= :dayStart) AS bookings
        """
    )
    fun observeDashboardStats(dayStart: Long): Flow<DashboardStats>
}

@Dao
interface ActivityEventDao {
    @Query("SELECT * FROM activity_events ORDER BY occurredAt DESC LIMIT 150")
    fun observeRecent(): Flow<List<ActivityEventEntity>>

    @Query("SELECT * FROM activity_events WHERE customerId = :customerId ORDER BY occurredAt DESC")
    fun observeForCustomer(customerId: String): Flow<List<ActivityEventEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: ActivityEventEntity)
}

@Dao
interface FollowUpTaskDao {
    @Query("SELECT * FROM follow_up_tasks WHERE status = 'PENDING' ORDER BY dueAt ASC")
    fun observePending(): Flow<List<FollowUpTaskEntity>>

    @Query("SELECT * FROM follow_up_tasks WHERE status = 'PENDING' ORDER BY dueAt ASC")
    suspend fun getPending(): List<FollowUpTaskEntity>

    @Query("SELECT * FROM follow_up_tasks WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): FollowUpTaskEntity?

    @Query("SELECT COUNT(*) FROM follow_up_tasks WHERE customerId = :customerId AND status = 'PENDING'")
    suspend fun countPendingForCustomer(customerId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(task: FollowUpTaskEntity)

    @Update
    suspend fun update(task: FollowUpTaskEntity)
}

@Dao
interface AutomationSettingsDao {
    @Query("SELECT * FROM automation_settings WHERE id = 1 LIMIT 1")
    suspend fun get(): AutomationSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(settings: AutomationSettingsEntity)
}

@Database(
    entities = [
        CustomerEntity::class,
        ActivityEventEntity::class,
        FollowUpTaskEntity::class,
        AutomationSettingsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LeadKallDatabase : RoomDatabase() {
    abstract fun customerDao(): CustomerDao
    abstract fun activityEventDao(): ActivityEventDao
    abstract fun followUpTaskDao(): FollowUpTaskDao
    abstract fun automationSettingsDao(): AutomationSettingsDao
}

object LeadKallDatabaseProvider {
    @Volatile
    private var instance: LeadKallDatabase? = null

    fun get(context: Context): LeadKallDatabase {
        return instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }
    }

    private fun build(context: Context): LeadKallDatabase {
        System.loadLibrary("sqlcipher")
        val passphrase = DatabaseKeyManager.getOrCreatePassphrase(context)
        val factory = SupportOpenHelperFactory(passphrase)

        return Room.databaseBuilder(
            context,
            LeadKallDatabase::class.java,
            "leadkall-secure.db"
        )
            .openHelperFactory(factory)
            .build()
    }
}
