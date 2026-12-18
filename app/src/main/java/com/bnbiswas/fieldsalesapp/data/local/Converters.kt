package com.bnbiswas.fieldsalesapp.data.local

import androidx.room.TypeConverter
import com.bnbiswas.fieldsalesapp.domain.model.AlertType
import com.bnbiswas.fieldsalesapp.domain.model.CheckInOutcome
import com.bnbiswas.fieldsalesapp.domain.model.LocationSource
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.QueueOpType
import com.bnbiswas.fieldsalesapp.domain.model.QueueState
import com.bnbiswas.fieldsalesapp.domain.model.SyncStatus
import org.json.JSONArray

class Converters {
    @TypeConverter
    fun fromStringList(list: List<String>): String {
        val array = JSONArray()
        list.forEach { array.put(it) }
        return array.toString()
    }

    @TypeConverter
    fun toStringList(json: String): List<String> {
        if (json.isBlank()) return emptyList()
        val array = JSONArray(json)
        return List(array.length()) { index -> array.getString(index) }
    }

    @TypeConverter
    fun fromSyncStatus(value: SyncStatus): String = value.name

    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus = SyncStatus.valueOf(value)

    @TypeConverter
    fun fromQueueState(value: QueueState): String = value.name

    @TypeConverter
    fun toQueueState(value: String): QueueState = QueueState.valueOf(value)

    @TypeConverter
    fun fromQueueOpType(value: QueueOpType): String = value.name

    @TypeConverter
    fun toQueueOpType(value: String): QueueOpType = QueueOpType.valueOf(value)

    @TypeConverter
    fun fromCheckInOutcome(value: CheckInOutcome): String = value.name

    @TypeConverter
    fun toCheckInOutcome(value: String): CheckInOutcome = CheckInOutcome.valueOf(value)

    @TypeConverter
    fun fromOrderStatus(value: OrderStatus): String = value.name

    @TypeConverter
    fun toOrderStatus(value: String): OrderStatus = OrderStatus.valueOf(value)

    @TypeConverter
    fun fromLocationSource(value: LocationSource): String = value.name

    @TypeConverter
    fun toLocationSource(value: String): LocationSource = LocationSource.valueOf(value)

    @TypeConverter
    fun fromAlertType(value: AlertType): String = value.name

    @TypeConverter
    fun toAlertType(value: String): AlertType = AlertType.valueOf(value)
}
