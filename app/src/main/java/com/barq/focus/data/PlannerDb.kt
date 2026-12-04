/*
 * Focus: focus, notes and study tools for Android
 * Copyright (C) 2026 MR.English2008
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, version 3 only.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.barq.focus.data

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

object TaskStatus {
    const val ACTIVE = "ACTIVE"
    const val QUEUED = "QUEUED"
    const val BACKLOG = "BACKLOG"
    const val DONE = "DONE"
}

object RuleKind {
    const val STUDY = "STUDY"
    const val FIXED = "FIXED"
    const val HABIT = "HABIT"
}

/**
 * Date-bound or queued task powering the One-Task Plate + sequential queue + Backlog Pool.
 * Each subject has at most one [TaskStatus.ACTIVE] task on any day's main plate; secondary tasks
 * wait in [TaskStatus.QUEUED] or [TaskStatus.BACKLOG].
 */
@Entity(
    tableName = "scheduled_tasks",
    indices = [
        Index("date"),
        Index("subject"),
        Index("status"),
    ]
)
data class ScheduledTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val date: String,                       // YYYY-MM-DD (Focus DayClock date)
    val subject: String,
    val task: String,
    val minutes: Int = 60,
    val reward: Int = 10,
    val timeHm: String = "",                // Optional HH:mm fixed slot on Daily Path
    val bufferMin: Int = 0,                 // Optional commute/prep buffer minutes before timeHm
    val status: String = TaskStatus.QUEUED, // ACTIVE | QUEUED | BACKLOG | DONE
    val isHabitAnchor: Boolean = false,
    val ttsPrompt: String = "",
    val audioUri: String = "",
    val sourceRuleId: Long = 0L,
    val rolloverCount: Int = 0,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L,
)

/**
 * Weekly recurring template mapped to days of week (MON..SUN).
 * Auto-populates Today at midnight via WorkManager and renders on the Daily Path timeline.
 */
@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val subject: String,
    val daysCsv: String,                    // e.g. "SUN,MON,TUE,WED,THU"
    val daysMask: Int,                      // bit 0 = MON .. bit 6 = SUN; 0 = every day
    val task: String,
    val minutes: Int = 60,
    val reward: Int = 10,
    val timeHm: String = "",                // Optional HH:mm slot
    val bufferMin: Int = 0,                 // Commute or prep buffer in minutes
    val kind: String = RuleKind.STUDY,      // STUDY | FIXED | HABIT
    val ttsPrompt: String = "",
    val audioUri: String = "",
    val enabled: Boolean = true,
)

/**
 * Per-day rollup & free-day marker for the Hybrid Calendar ("Next Free Slot" & daily metrics).
 */
@Entity(tableName = "daily_logs")
data class DailyLogEntity(
    @PrimaryKey val date: String,           // YYYY-MM-DD
    val isFreeDay: Boolean = false,         // Marked as low-commitment / free day
    val plannedCount: Int = 0,
    val completedCount: Int = 0,
    val rolledToBacklogCount: Int = 0,
    val focusedMinutes: Int = 0,
    val treatEarnedMin: Int = 0,
    val note: String = "",
)

@Dao
interface ScheduledTaskDao {
    @Query("SELECT * FROM scheduled_tasks WHERE date = :date ORDER BY CASE WHEN timeHm != '' THEN 0 ELSE 1 END, timeHm ASC, sortOrder ASC, id ASC")
    fun observeForDate(date: String): Flow<List<ScheduledTaskEntity>>

    @Query("SELECT * FROM scheduled_tasks WHERE status = 'BACKLOG' ORDER BY rolloverCount DESC, sortOrder ASC, id ASC")
    fun observeBacklog(): Flow<List<ScheduledTaskEntity>>

    @Query("SELECT * FROM scheduled_tasks WHERE date > :today AND status != 'DONE' ORDER BY date ASC, timeHm ASC, sortOrder ASC, id ASC")
    fun observeUpcoming(today: String): Flow<List<ScheduledTaskEntity>>

    @Query("SELECT * FROM scheduled_tasks WHERE date >= :fromDate ORDER BY date ASC, timeHm ASC, sortOrder ASC, id ASC")
    fun observeFromDate(fromDate: String): Flow<List<ScheduledTaskEntity>>

    @Query("SELECT * FROM scheduled_tasks WHERE date = :date ORDER BY sortOrder ASC, id ASC")
    suspend fun getForDate(date: String): List<ScheduledTaskEntity>

    @Query("SELECT * FROM scheduled_tasks WHERE date = :date ORDER BY sortOrder ASC, id ASC")
    fun getForDateBlocking(date: String): List<ScheduledTaskEntity>

    @Query("SELECT * FROM scheduled_tasks WHERE date < :today AND status IN ('ACTIVE', 'QUEUED') ORDER BY date ASC, id ASC")
    suspend fun getStaleUnfinished(today: String): List<ScheduledTaskEntity>

    @Query("SELECT * FROM scheduled_tasks WHERE status = 'BACKLOG' ORDER BY sortOrder ASC, id ASC")
    suspend fun getBacklog(): List<ScheduledTaskEntity>

    @Query("SELECT * FROM scheduled_tasks WHERE date >= :fromDate AND status != 'DONE'")
    suspend fun getOpenFrom(fromDate: String): List<ScheduledTaskEntity>

    @Query("SELECT * FROM scheduled_tasks WHERE id = :id")
    suspend fun getById(id: Long): ScheduledTaskEntity?

    @Query("SELECT * FROM scheduled_tasks WHERE date = :date AND LOWER(subject) = LOWER(:subject) AND status != 'DONE' ORDER BY sortOrder ASC, id ASC")
    suspend fun getOpenForSubject(date: String, subject: String): List<ScheduledTaskEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM scheduled_tasks WHERE date = :date AND sourceRuleId = :ruleId)")
    suspend fun hasRuleTaskOnDate(date: String, ruleId: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM scheduled_tasks WHERE date = :date AND LOWER(subject) = LOWER(:subject) AND LOWER(task) = LOWER(:task))")
    suspend fun existsBySubjectAndTask(date: String, subject: String, task: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: ScheduledTaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<ScheduledTaskEntity>): List<Long>

    @Update
    suspend fun update(item: ScheduledTaskEntity)

    @Delete
    suspend fun delete(item: ScheduledTaskEntity)

    @Query("DELETE FROM scheduled_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM scheduled_tasks WHERE date = :date AND isHabitAnchor = 0")
    suspend fun deleteStudyForDate(date: String)

    @Query("DELETE FROM scheduled_tasks WHERE date >= :fromDate AND isHabitAnchor = 0")
    suspend fun deleteStudyFromDate(fromDate: String)

    @Query("DELETE FROM scheduled_tasks WHERE status = 'BACKLOG'")
    suspend fun deleteBacklog()

    @Query("DELETE FROM scheduled_tasks WHERE date = :date AND isHabitAnchor = 1")
    suspend fun deleteHabitsForDate(date: String)

    @Query("DELETE FROM scheduled_tasks")
    suspend fun deleteAll()

    @Query("SELECT * FROM scheduled_tasks WHERE status != 'DONE' ORDER BY date ASC, sortOrder ASC, id ASC")
    suspend fun getAllOpen(): List<ScheduledTaskEntity>

    @Query("UPDATE scheduled_tasks SET reward = :reward WHERE id = :id")
    suspend fun updateReward(id: Long, reward: Int)

    @Query("UPDATE scheduled_tasks SET date = :newDate, status = :newStatus WHERE id = :id")
    suspend fun reschedule(id: Long, newDate: String, newStatus: String)
}

@Dao
interface RecurringRuleDao {
    @Query("SELECT * FROM recurring_rules ORDER BY timeHm ASC, id ASC")
    fun observeAll(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules ORDER BY timeHm ASC, id ASC")
    suspend fun getAll(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE enabled = 1 ORDER BY timeHm ASC, id ASC")
    suspend fun getEnabled(): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE LOWER(subject) = LOWER(:subject) AND LOWER(task) = LOWER(:task) AND daysMask = :daysMask LIMIT 1")
    suspend fun findDuplicate(subject: String, task: String, daysMask: Int): RecurringRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: RecurringRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(rules: List<RecurringRuleEntity>)

    @Update
    suspend fun update(rule: RecurringRuleEntity)

    @Query("UPDATE recurring_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM recurring_rules WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM recurring_rules")
    suspend fun deleteAll()
}

@Dao
interface DailyLogDao {
    @Query("SELECT * FROM daily_logs WHERE date >= :fromDate ORDER BY date ASC")
    fun observeFrom(fromDate: String): Flow<List<DailyLogEntity>>

    @Query("SELECT * FROM daily_logs ORDER BY date DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<DailyLogEntity>>

    @Query("SELECT * FROM daily_logs WHERE date = :date")
    suspend fun getByDate(date: String): DailyLogEntity?

    @Query("SELECT * FROM daily_logs WHERE date > :fromDate AND isFreeDay = 1 ORDER BY date ASC")
    suspend fun getFreeDaysAfter(fromDate: String): List<DailyLogEntity>

    @Query("SELECT * FROM daily_logs WHERE date >= :fromDate ORDER BY date ASC")
    suspend fun getFrom(fromDate: String): List<DailyLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: DailyLogEntity)
}

@Database(
    entities = [
        ScheduledTaskEntity::class,
        RecurringRuleEntity::class,
        DailyLogEntity::class,
    ],
    version = 1,
    exportSchema = false
)
abstract class FocusPlannerDatabase : RoomDatabase() {
    abstract fun scheduledTasks(): ScheduledTaskDao
    abstract fun recurringRules(): RecurringRuleDao
    abstract fun dailyLogs(): DailyLogDao

    companion object {
        @Volatile private var instance: FocusPlannerDatabase? = null

        fun get(ctx: Context): FocusPlannerDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    ctx.applicationContext,
                    FocusPlannerDatabase::class.java,
                    "focus_planner.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
    }
}
