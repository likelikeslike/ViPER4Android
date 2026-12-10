package com.llsl.viper4android.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.llsl.viper4android.data.model.DeviceSettings
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceSettingsDao {
    @Query("SELECT * FROM device_settings ORDER BY last_connected DESC")
    fun getAll(): Flow<List<DeviceSettings>>

    @Query("SELECT * FROM device_settings WHERE device_id = :deviceId")
    suspend fun getByDeviceId(deviceId: String): DeviceSettings?

    @Query(
        """
        UPDATE OR IGNORE device_settings SET device_id = :deviceId
        WHERE device_id = :legacyId AND device_name = :productName
        """,
    )
    suspend fun migrateUsbProfile(
        legacyId: String,
        deviceId: String,
        productName: String,
    )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(settings: DeviceSettings)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: DeviceSettings)

    @Query("UPDATE device_settings SET device_name = :name WHERE device_id = :deviceId")
    suspend fun rename(
        deviceId: String,
        name: String,
    )

    @Query("DELETE FROM device_settings WHERE device_id = :deviceId")
    suspend fun deleteByDeviceId(deviceId: String)

    @Query("UPDATE device_settings SET last_connected = :time WHERE device_id = :deviceId")
    suspend fun updateLastConnected(
        deviceId: String,
        time: Long,
    )
}
