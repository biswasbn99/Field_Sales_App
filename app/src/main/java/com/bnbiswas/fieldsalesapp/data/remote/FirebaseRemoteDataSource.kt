package com.bnbiswas.fieldsalesapp.data.remote

import com.bnbiswas.fieldsalesapp.data.remote.dto.CheckInDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.OrderLineDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ProductDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.ShopDto
import com.bnbiswas.fieldsalesapp.data.remote.dto.UserProfileDto
import com.bnbiswas.fieldsalesapp.domain.model.OrderStatus
import com.bnbiswas.fieldsalesapp.domain.model.UserRole
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import android.util.Base64
import dagger.Lazy
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseRemoteDataSource @Inject constructor(
    private val authLazy: Lazy<FirebaseAuth>,
    private val firestoreLazy: Lazy<FirebaseFirestore>,
    private val storageLazy: Lazy<FirebaseStorage>
) : RemoteDataSource {

    private val auth: FirebaseAuth get() = authLazy.get()
    private val firestore: FirebaseFirestore get() = firestoreLazy.get()
    private val storage: FirebaseStorage get() = storageLazy.get()

    override suspend fun signIn(email: String, password: String): UserProfileDto {
        try {
            val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
            val uid = result.user?.uid
                ?: throw RemoteCallException(RemoteExceptionCode.Auth, "Authentication failed")
            val userDoc = firestore.collection("users").document(uid).get().await()
            if (!userDoc.exists()) {
                auth.signOut()
                throw RemoteCallException(RemoteExceptionCode.Auth, "User profile not configured in Firestore")
            }
            val active = userDoc.getBoolean("active") ?: true
            if (!active) {
                auth.signOut()
                throw RemoteCallException(RemoteExceptionCode.Auth, "Account is disabled")
            }
            val role = UserRole.fromRaw(userDoc.getString("role"))
                ?: throw RemoteCallException(RemoteExceptionCode.Auth, "Invalid user role")
            return UserProfileDto(
                uid = uid,
                name = userDoc.getString("name") ?: email,
                email = result.user?.email ?: email,
                role = role,
                active = active
            )
        } catch (e: RemoteCallException) {
            throw e
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            throw RemoteCallException(RemoteExceptionCode.Auth, "Invalid email or password", e)
        } catch (e: FirebaseAuthInvalidUserException) {
            throw RemoteCallException(RemoteExceptionCode.Auth, "Account not found", e)
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun signOut() {
        auth.signOut()
    }

    override fun currentUid(): String? = try {
        auth.currentUser?.uid
    } catch (_: IllegalStateException) {
        null
    }

    override suspend fun verifySessionValid(): Boolean {
        val user = auth.currentUser ?: return false
        return try {
            user.getIdToken(false).await()
            true
        } catch (e: Exception) {
            false
        }
    }

    override suspend fun pullAssignedShops(repId: String, updatedAfter: Long): List<ShopDto> {
        return try {
            val snapshot = firestore.collection("shops")
                .whereGreaterThan("updatedAt", updatedAfter)
                .get()
                .await()
            snapshot.documents.mapNotNull { it.toShopDto() }
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun pullProducts(updatedAfter: Long): List<ProductDto> {
        return try {
            val snapshot = firestore.collection("products")
                .whereGreaterThan("updatedAt", updatedAfter)
                .get()
                .await()
            snapshot.documents.mapNotNull { it.toProductDto() }
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun pullRepCheckIns(repId: String): List<CheckInDto> {
        return try {
            val snapshot = firestore.collection("checkins")
                .whereEqualTo("repId", repId)
                .get()
                .await()
            snapshot.documents.mapNotNull { it.toCheckInDto() }
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun pullRepOrders(repId: String, updatedAfter: Long): List<OrderDto> {
        return try {
            val snapshot = firestore.collection("orders")
                .whereEqualTo("repId", repId)
                .get()
                .await()
            snapshot.documents.mapNotNull { it.toOrderDto() }
                .filter { it.updatedAt > updatedAfter }
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun uploadCheckIn(checkIn: CheckInDto): Long {
        return try {
            val docRef = firestore.collection("checkins").document(checkIn.id)
            val data = hashMapOf(
                "repId" to checkIn.repId,
                "repName" to checkIn.repName,
                "shopId" to checkIn.shopId,
                "shopName" to checkIn.shopName,
                "visitDate" to checkIn.visitDate,
                "lat" to checkIn.lat,
                "lng" to checkIn.lng,
                "accuracyM" to checkIn.accuracyM,
                "locationSource" to checkIn.locationSource,
                "distanceFromShopM" to checkIn.distanceFromShopM,
                "flags" to checkIn.flags,
                "outOfRangeReason" to checkIn.outOfRangeReason,
                "outcome" to checkIn.outcome,
                "noOrderReason" to checkIn.noOrderReason,
                "note" to checkIn.note,
                "photoPath" to checkIn.photoPath,
                "photoUrl" to checkIn.photoUrl,
                "clientTime" to checkIn.clientTime,
                "syncedAt" to FieldValue.serverTimestamp(),
                "appVersion" to checkIn.appVersion
            )
            docRef.set(data).await()
            System.currentTimeMillis()
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun createOrder(order: OrderDto): Long {
        return try {
            val docRef = firestore.collection("orders").document(order.id)
            val now = System.currentTimeMillis()
            val data = orderToMap(order, serverVer = 1, updatedAt = now)
            docRef.set(data).await()
            now
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun updateOrder(order: OrderDto, baseServerVer: Int): OrderDto {
        return try {
            val docRef = firestore.collection("orders").document(order.id)
            val now = System.currentTimeMillis()
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    throw RemoteCallException(RemoteExceptionCode.Permanent, "Order not found on server")
                }
                val currentStatus = snap.getString("status") ?: OrderStatus.PLACED.name
                val currentVer = (snap.getLong("serverVer") ?: 1L).toInt()
                if (currentStatus == OrderStatus.CANCELLED.name) {
                    throw RemoteCallException(RemoteExceptionCode.Conflict, "Order was cancelled by manager")
                }
                if (currentVer != baseServerVer) {
                    throw RemoteCallException(RemoteExceptionCode.Conflict, "Order was modified on server")
                }
                val nextVer = currentVer + 1
                tx.set(docRef, orderToMap(order, serverVer = nextVer, updatedAt = now))
                order.copy(serverVer = nextVer, updatedAt = now, syncedAt = now)
            }.await()
        } catch (e: RemoteCallException) {
            throw e
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override fun observeCheckInsByDate(visitDate: String): Flow<List<CheckInDto>> = callbackFlow {
        val reg = try {
            firestore.collection("checkins")
                .whereEqualTo("visitDate", visitDate)
                .addSnapshotListener { snap, err ->
                    if (err != null) return@addSnapshotListener
                    val list = snap?.documents?.mapNotNull { it.toCheckInDto() }.orEmpty()
                    trySend(list)
                }
        } catch (_: IllegalStateException) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        awaitClose { reg.remove() }
    }

    override fun observeOrdersByDate(visitDate: String): Flow<List<OrderDto>> = callbackFlow {
        val reg = try {
            firestore.collection("orders")
                .whereEqualTo("visitDate", visitDate)
                .addSnapshotListener { snap, err ->
                    if (err != null) return@addSnapshotListener
                    val list = snap?.documents?.mapNotNull { it.toOrderDto() }.orEmpty()
                    trySend(list)
                }
        } catch (_: IllegalStateException) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        awaitClose { reg.remove() }
    }

    override fun observeAllReps(): Flow<List<UserProfileDto>> = callbackFlow {
        val reg = try {
            firestore.collection("users")
                .whereEqualTo("role", UserRole.REP.raw)
                .addSnapshotListener { snap, err ->
                    if (err != null) return@addSnapshotListener
                    val list = snap?.documents?.mapNotNull { doc ->
                        UserProfileDto(
                            uid = doc.id,
                            name = doc.getString("name") ?: doc.id,
                            email = doc.getString("email") ?: "",
                            role = UserRole.REP,
                            active = doc.getBoolean("active") ?: true,
                            lastLat = doc.getDouble("lastLat"),
                            lastLng = doc.getDouble("lastLng"),
                            lastLocationAt = doc.readMillis("lastLocationAt")
                        )
                    }.orEmpty()
                    trySend(list)
                }
        } catch (_: IllegalStateException) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        awaitClose { reg.remove() }
    }

    override suspend fun updateRepLocation(repId: String, lat: Double, lng: Double, atMs: Long) {
        try {
            firestore.collection("users").document(repId)
                .update(
                    mapOf(
                        "lastLat" to lat,
                        "lastLng" to lng,
                        "lastLocationAt" to atMs
                    )
                )
                .await()
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun getCheckInById(checkInId: String): CheckInDto? {
        return try {
            firestore.collection("checkins").document(checkInId).get().await().toCheckInDto()
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun getOrderById(orderId: String): OrderDto? {
        return try {
            firestore.collection("orders").document(orderId).get().await().toOrderDto()
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun cancelOrder(orderId: String, reason: String) {
        try {
            val docRef = firestore.collection("orders").document(orderId)
            val now = System.currentTimeMillis()
            firestore.runTransaction { tx ->
                val snap = tx.get(docRef)
                val ver = (snap.getLong("serverVer") ?: 1L).toInt()
                tx.update(
                    docRef,
                    mapOf(
                        "status" to OrderStatus.CANCELLED.name,
                        "cancelledReason" to reason,
                        "serverVer" to ver + 1,
                        "updatedAt" to now
                    )
                )
            }.await()
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun markOrderReviewed(orderId: String) {
        try {
            val now = System.currentTimeMillis()
            firestore.collection("orders").document(orderId)
                .update(mapOf("reviewed" to true, "updatedAt" to now))
                .await()
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }

    override suspend fun loadPhotoBytes(photoPath: String): ByteArray? {
        return try {
            if (photoPath.startsWith("checkins/") && photoPath.endsWith("/photo/main")) {
                val snap = firestore.document(photoPath).get().await()
                val base64 = snap.getString("data") ?: return null
                Base64.decode(base64, Base64.DEFAULT)
            } else if (photoPath.isNotBlank()) {
                storage.reference.child(photoPath).getBytes(1024 * 1024).await()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun orderToMap(order: OrderDto, serverVer: Int, updatedAt: Long): Map<String, Any?> = hashMapOf(
        "repId" to order.repId,
        "repName" to order.repName,
        "shopId" to order.shopId,
        "shopName" to order.shopName,
        "checkInId" to order.checkInId,
        "visitDate" to order.visitDate,
        "lat" to order.lat,
        "lng" to order.lng,
        "status" to order.status,
        "serverVer" to serverVer,
        "lines" to order.lines.map { line ->
            mapOf(
                "productId" to line.productId,
                "name" to line.name,
                "qty" to line.qty,
                "unitPricePaisa" to line.unitPricePaisa,
                "priceVersion" to line.priceVersion,
                "currentPricePaisaAtSync" to line.currentPricePaisaAtSync,
                "lineFlags" to line.lineFlags
            )
        },
        "totalPaisa" to order.totalPaisa,
        "note" to order.note,
        "flags" to order.flags,
        "reviewed" to order.reviewed,
        "cancelledReason" to order.cancelledReason,
        "clientTime" to order.clientTime,
        "syncedAt" to FieldValue.serverTimestamp(),
        "updatedAt" to updatedAt
    )

    private fun DocumentSnapshot.toShopDto(): ShopDto? {
        if (!exists()) return null
        return ShopDto(
            id = id,
            name = getString("name") ?: return null,
            address = getString("address") ?: "",
            lat = getDouble("lat") ?: 0.0,
            lng = getDouble("lng") ?: 0.0,
            assignedRepId = getString("assignedRepId") ?: "",
            active = getBoolean("active") ?: true,
            updatedAt = readMillis("updatedAt") ?: 0L
        )
    }

    private fun DocumentSnapshot.toProductDto(): ProductDto? {
        if (!exists()) return null
        return ProductDto(
            id = id,
            name = getString("name") ?: return null,
            sku = getString("sku") ?: "",
            unit = getString("unit") ?: "pcs",
            pricePaisa = getLong("pricePaisa") ?: 0L,
            priceVersion = (getLong("priceVersion") ?: 1L).toInt(),
            active = getBoolean("active") ?: true,
            updatedAt = readMillis("updatedAt") ?: 0L
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toCheckInDto(): CheckInDto? {
        if (!exists()) return null
        return CheckInDto(
            id = id,
            repId = getString("repId") ?: "",
            repName = getString("repName") ?: "",
            shopId = getString("shopId") ?: "",
            shopName = getString("shopName") ?: "",
            visitDate = getString("visitDate") ?: "",
            lat = getDouble("lat") ?: 0.0,
            lng = getDouble("lng") ?: 0.0,
            accuracyM = (getDouble("accuracyM") ?: 0.0).toFloat(),
            locationSource = getString("locationSource") ?: "GPS",
            distanceFromShopM = getDouble("distanceFromShopM") ?: 0.0,
            flags = (get("flags") as? List<String>).orEmpty(),
            outOfRangeReason = getString("outOfRangeReason"),
            outcome = getString("outcome") ?: "NO_ORDER",
            noOrderReason = getString("noOrderReason"),
            note = getString("note"),
            photoPath = getString("photoPath") ?: "",
            photoUrl = getString("photoUrl"),
            clientTime = readMillis("clientTime") ?: 0L,
            syncedAt = readMillis("syncedAt"),
            appVersion = getString("appVersion") ?: ""
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toOrderDto(): OrderDto? {
        if (!exists()) return null
        val rawLines = (get("lines") as? List<Map<String, Any?>>).orEmpty()
        val lines = rawLines.map { m ->
            OrderLineDto(
                productId = m["productId"] as? String ?: "",
                name = m["name"] as? String ?: "",
                qty = (m["qty"] as? Number)?.toInt() ?: 0,
                unitPricePaisa = (m["unitPricePaisa"] as? Number)?.toLong() ?: 0L,
                priceVersion = (m["priceVersion"] as? Number)?.toInt() ?: 1,
                currentPricePaisaAtSync = (m["currentPricePaisaAtSync"] as? Number)?.toLong(),
                lineFlags = (m["lineFlags"] as? List<String>).orEmpty()
            )
        }
        return OrderDto(
            id = id,
            repId = getString("repId") ?: "",
            repName = getString("repName") ?: "",
            shopId = getString("shopId") ?: "",
            shopName = getString("shopName") ?: "",
            checkInId = getString("checkInId") ?: "",
            visitDate = getString("visitDate") ?: "",
            lat = getDouble("lat") ?: 0.0,
            lng = getDouble("lng") ?: 0.0,
            status = getString("status") ?: OrderStatus.PLACED.name,
            serverVer = (getLong("serverVer") ?: 1L).toInt(),
            lines = lines,
            totalPaisa = getLong("totalPaisa") ?: 0L,
            note = getString("note"),
            flags = (get("flags") as? List<String>).orEmpty(),
            reviewed = getBoolean("reviewed") ?: false,
            cancelledReason = getString("cancelledReason"),
            clientTime = readMillis("clientTime") ?: 0L,
            syncedAt = readMillis("syncedAt"),
            updatedAt = readMillis("updatedAt") ?: 0L
        )
    }

    private fun DocumentSnapshot.readMillis(field: String): Long? {
        val value = get(field) ?: return null
        return when (value) {
            is Number -> value.toLong()
            is Timestamp -> value.toDate().time
            else -> null
        }
    }
}

fun mapFirebaseException(e: Exception): RemoteCallException {
    if (e is RemoteCallException) return e
    if (e is FirebaseFirestoreException) {
        return when (e.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.ABORTED ->
                RemoteCallException(RemoteExceptionCode.Transient, e.message ?: "Network error", e)
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                RemoteCallException(RemoteExceptionCode.Auth, "Authentication expired", e)
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            FirebaseFirestoreException.Code.INVALID_ARGUMENT ->
                RemoteCallException(RemoteExceptionCode.Permanent, e.message ?: "Permission denied", e)
            else ->
                RemoteCallException(RemoteExceptionCode.Transient, e.message ?: "Firestore error", e)
        }
    }
    return RemoteCallException(RemoteExceptionCode.Transient, e.message ?: "Remote error", e)
}
