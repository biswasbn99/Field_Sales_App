package com.bnbiswas.fieldsalesapp.domain.model

enum class UserRole(val raw: String) {
    REP("rep"),
    MANAGER("manager");

    companion object {
        fun fromRaw(raw: String?): UserRole? = entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) }
    }
}

enum class SyncStatus {
    PENDING,
    SYNCING,
    SYNCED,
    FAILED,
    REJECTED
}

enum class QueueState {
    PENDING,
    IN_PROGRESS,
    DONE,
    FAILED,
    REJECTED,
    BLOCKED
}

enum class QueueOpType {
    CREATE_CHECKIN,
    CREATE_ORDER,
    UPDATE_ORDER
}

enum class CheckInOutcome {
    ORDER_TAKEN,
    NO_ORDER
}

enum class OrderStatus {
    PLACED,
    CANCELLED
}

enum class LocationSource {
    GPS,
    LAST_KNOWN
}

enum class AlertType {
    ORDER_CANCELLED,
    ORDER_CHANGED,
    SYNC_REJECTED,
    PRICE_FLAG
}
