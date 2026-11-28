package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "custom_days",
    foreignKeys = [
        ForeignKey(
            entity = CustomMonthEntity::class,
            parentColumns = ["id"],
            childColumns = ["monthId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("monthId")]
)
data class CustomDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val monthId: Long,
    val dayOfMonth: Int,
    val fajrMin: Int,
    val sunriseMin: Int,
    val dhuhrMin: Int,
    val asrMin: Int,
    val maghribMin: Int,
    val ishaMin: Int
)

data class CustomMonthWithDays(
    @Embedded val month: CustomMonthEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "monthId"
    )
    val days: List<CustomDayEntity>
)
