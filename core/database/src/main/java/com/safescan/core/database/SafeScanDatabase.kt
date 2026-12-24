package com.safescan.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.safescan.core.database.dao.FileFingerprintDao
import com.safescan.core.database.dao.MalwareSignatureDao
import com.safescan.core.database.dao.ScanFindingDao
import com.safescan.core.database.dao.ScanSessionDao
import com.safescan.core.database.entity.FileFingerprintEntity
import com.safescan.core.database.entity.MalwareSignatureEntity
import com.safescan.core.database.entity.ScanFindingEntity
import com.safescan.core.database.entity.ScanSessionEntity

@Database(
    entities = [
        ScanSessionEntity::class,
        ScanFindingEntity::class,
        MalwareSignatureEntity::class,
        FileFingerprintEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class SafeScanDatabase : RoomDatabase() {
    abstract fun scanSessionDao(): ScanSessionDao
    abstract fun scanFindingDao(): ScanFindingDao
    abstract fun malwareSignatureDao(): MalwareSignatureDao
    abstract fun fileFingerprintDao(): FileFingerprintDao

    companion object {
        const val DATABASE_NAME = "safescan.db"
    }
}
