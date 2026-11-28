package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomScheduleDao {

    @Transaction
    @Query("SELECT * FROM custom_months ORDER BY year DESC, month DESC, updatedAt DESC")
    fun observeAllSchedules(): Flow<List<CustomMonthWithDays>>

    @Transaction
    @Query("SELECT * FROM custom_months WHERE year = :year AND month = :month AND isActive = 1 LIMIT 1")
    fun observeActiveScheduleForMonth(year: Int, month: Int): Flow<CustomMonthWithDays?>

    @Transaction
    @Query("SELECT * FROM custom_months WHERE id = :scheduleId LIMIT 1")
    suspend fun getScheduleById(scheduleId: Long): CustomMonthWithDays?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMonth(month: CustomMonthEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDays(days: List<CustomDayEntity>)

    @Update
    suspend fun updateDay(day: CustomDayEntity)

    @Query("UPDATE custom_months SET isActive = 0 WHERE year = :year AND month = :month")
    suspend fun deactivateMonth(year: Int, month: Int)

    @Query("UPDATE custom_months SET isActive = 1, updatedAt = :timestamp WHERE id = :scheduleId")
    suspend fun activateById(scheduleId: Long, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE custom_months SET name = :newName, updatedAt = :timestamp WHERE id = :scheduleId")
    suspend fun renameSchedule(scheduleId: Long, newName: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM custom_months WHERE id = :scheduleId")
    suspend fun deleteSchedule(scheduleId: Long)

    @Transaction
    suspend fun saveAndActivateSchedule(
        monthEntity: CustomMonthEntity,
        dayEntities: List<CustomDayEntity>
    ): Long {
        deactivateMonth(monthEntity.year, monthEntity.month)
        val newMonthId = insertMonth(monthEntity.copy(isActive = true))
        val linkedDays = dayEntities.map { it.copy(monthId = newMonthId) }
        insertDays(linkedDays)
        return newMonthId
    }

    @Transaction
    suspend fun switchActiveSchedule(scheduleId: Long, year: Int, month: Int) {
        deactivateMonth(year, month)
        activateById(scheduleId)
    }

    @Transaction
    suspend fun upsertSingleDay(
        monthId: Long,
        dayOfMonth: Int,
        fajrMin: Int,
        sunriseMin: Int,
        dhuhrMin: Int,
        asrMin: Int,
        maghribMin: Int,
        ishaMin: Int
    ) {
        val existing = getDayEntity(monthId, dayOfMonth)
        if (existing != null) {
            updateDay(
                existing.copy(
                    fajrMin = fajrMin,
                    sunriseMin = sunriseMin,
                    dhuhrMin = dhuhrMin,
                    asrMin = asrMin,
                    maghribMin = maghribMin,
                    ishaMin = ishaMin
                )
            )
        } else {
            insertDays(
                listOf(
                    CustomDayEntity(
                        monthId = monthId,
                        dayOfMonth = dayOfMonth,
                        fajrMin = fajrMin,
                        sunriseMin = sunriseMin,
                        dhuhrMin = dhuhrMin,
                        asrMin = asrMin,
                        maghribMin = maghribMin,
                        ishaMin = ishaMin
                    )
                )
            )
        }
        touchSchedule(monthId, System.currentTimeMillis())
    }

    @Query("SELECT * FROM custom_days WHERE monthId = :monthId AND dayOfMonth = :dayOfMonth LIMIT 1")
    suspend fun getDayEntity(monthId: Long, dayOfMonth: Int): CustomDayEntity?

    @Query("UPDATE custom_months SET updatedAt = :timestamp WHERE id = :scheduleId")
    suspend fun touchSchedule(scheduleId: Long, timestamp: Long)
}
