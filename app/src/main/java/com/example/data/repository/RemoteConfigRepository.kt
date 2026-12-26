package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.AppEndpointsDto
import com.example.data.model.CuratedRssCategoryDto
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

class RemoteConfigRepository(
    context: Context? = null,
    private val explicitFirestore: FirebaseFirestore? = null
) {
    private val TAG = "RemoteConfigRepository"

    private val firestore: FirebaseFirestore? by lazy {
        explicitFirestore ?: try {
            val dbId = context?.applicationContext?.getString(R.string.firestore_database_id).orEmpty()
            if (dbId.isNotBlank()) {
                FirebaseFirestore.getInstance(dbId)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Named Firestore unavailable", e)
            null
        }
    }

    private val auth: FirebaseAuth? by lazy {
        try {
            FirebaseAuth.getInstance()
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads remote endpoint overrides ONLY while authenticated with FirebaseAuth,
     * preventing unauthenticated PERMISSION_DENIED errors on cold start.
     */
    fun getEndpoints(): Flow<AppEndpointsDto> = callbackFlow {
        val db = firestore
        val firebaseAuth = auth
        if (db == null || firebaseAuth == null) {
            close()
            return@callbackFlow
        }

        var loadedUid: String? = null

        fun fetchOnceIfSignedIn(uid: String?) {
            if (uid.isNullOrBlank() || loadedUid == uid) return
            loadedUid = uid
            val docPath = "app_config/endpoints"
            db.collection("app_config").document("endpoints")
                .get()
                .addOnSuccessListener { snapshot ->
                    if (snapshot != null && snapshot.exists()) {
                        try {
                            val endpoints = snapshot.toObject(AppEndpointsDto::class.java)
                            if (endpoints != null) {
                                trySend(endpoints)
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Error deserializing endpoints", e)
                        }
                    }
                }
                .addOnFailureListener { error ->
                    if (firebaseAuth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.GET, docPath)
                    }
                }
        }

        fetchOnceIfSignedIn(firebaseAuth.currentUser?.uid)

        val authListener = FirebaseAuth.AuthStateListener { state ->
            val uid = state.currentUser?.uid
            if (uid == null) {
                loadedUid = null
            } else {
                fetchOnceIfSignedIn(uid)
            }
        }
        firebaseAuth.addAuthStateListener(authListener)

        awaitClose {
            firebaseAuth.removeAuthStateListener(authListener)
        }
    }

    /**
     * Curated categories are served exclusively via Google Sheets CSV (LydraSheetRepository)
     * and Apple Podcasts fallback, avoiding unowned top-level Firestore collection list queries.
     */
    fun getDiscoveryConfig(): Flow<List<CuratedRssCategoryDto>> = flowOf(emptyList())

    @IgnoreExtraProperties
    data class DiscoveryConfigDoc(
        val categories: List<CuratedRssCategoryDto> = emptyList()
    )

    fun getCuratedCategories(): Flow<List<CuratedRssCategoryDto>> = flowOf(emptyList())

    fun getRssUrlsForCategory(categoryId: String): Flow<List<String>> {
        return getCuratedCategories().map { categories ->
            categories.find { it.categoryId == categoryId }?.rssUrls ?: emptyList()
        }
    }
}
