package com.bnbiswas.fieldsalesapp.data.remote

import android.net.Uri
import android.util.Base64
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Primary uploader using Firebase Cloud Storage, with automatic fallback to
 * Firestore sub-document Base64 storage if Storage is unavailable on Spark plan.
 */
@Singleton
class FirebasePhotoUploader @Inject constructor(
    private val storageLazy: Lazy<FirebaseStorage>,
    private val firestoreLazy: Lazy<FirebaseFirestore>
) : PhotoUploader {

    private val storage: FirebaseStorage get() = storageLazy.get()
    private val firestore: FirebaseFirestore get() = firestoreLazy.get()

    override suspend fun uploadCheckInPhoto(
        repId: String,
        checkInId: String,
        localFilePath: String
    ): Pair<String, String> {
        val file = File(localFilePath)
        if (!file.exists()) {
            throw RemoteCallException(RemoteExceptionCode.Permanent, "Local photo file missing: $localFilePath")
        }

        val storagePath = "checkin-photos/$repId/$checkInId.jpg"
        return try {
            val ref = storage.reference.child(storagePath)
            ref.putFile(Uri.fromFile(file)).await()
            val url = ref.downloadUrl.await().toString()
            storagePath to url
        } catch (e: StorageException) {
            Timber.w(e, "Storage upload failed (${e.errorCode}); falling back to Firestore photo sub-doc")
            uploadToFirestoreFallback(checkInId, file)
        } catch (e: Exception) {
            // If Storage bucket is not provisioned (e.g. Spark plan restriction), use Firestore fallback
            val msg = e.message.orEmpty()
            if (msg.contains("bucket", ignoreCase = true) || msg.contains("storage", ignoreCase = true)) {
                Timber.w(e, "Storage unavailable; falling back to Firestore photo sub-doc")
                uploadToFirestoreFallback(checkInId, file)
            } else {
                throw mapFirebaseException(e)
            }
        }
    }

    private suspend fun uploadToFirestoreFallback(checkInId: String, file: File): Pair<String, String> {
        return try {
            val bytes = file.readBytes()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val firestorePath = "checkins/$checkInId/photo/main"
            firestore.document(firestorePath)
                .set(mapOf("data" to encoded, "sizeBytes" to bytes.size.toLong()))
                .await()
            firestorePath to "firestore://$firestorePath"
        } catch (e: Exception) {
            throw mapFirebaseException(e)
        }
    }
}
