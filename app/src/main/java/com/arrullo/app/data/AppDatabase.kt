package com.arrullo.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        BabyEntity::class,
        CaregiverEntity::class,
        EventEntity::class,
        GrowthEntity::class,
        MilestoneEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun babies(): BabyDao
    abstract fun caregivers(): CaregiverDao
    abstract fun events(): EventDao
    abstract fun growth(): GrowthDao
    abstract fun milestones(): MilestoneDao
}
