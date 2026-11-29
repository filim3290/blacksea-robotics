package com.example.data

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun formatFirestoreDiagnostic(
    rootError: Throwable,
    operationType: OperationType,
    path: String?,
    authInfoJson: JSONObject = JSONObject()
): String {
    val firestoreException = rootError as? FirebaseFirestoreException
    val codeName = firestoreException?.code?.name ?: ""
    val rawMessage = rootError.message ?: rootError.toString()
    val needsIndex = firestoreException?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION ||
        rawMessage.contains("index", ignoreCase = true)

    val indexHint = if (needsIndex) {
        "Eksik Firestore bileşik indeksi (FAILED_PRECONDITION). 'firestore.indexes.json' dosyasını " +
            "'firebase deploy --only firestore:indexes' ile dağıtın veya hata mesajındaki Firebase Console bağlantısından indeksi oluşturun."
    } else {
        ""
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rawMessage)
        put("code", codeName)
        put("operationType", operationType.value)
        put("path", path)
        if (indexHint.isNotBlank()) {
            put("indexHint", indexHint)
        }
        put("authInfo", authInfoJson)
    }

    return errorInfoJson.toString()
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    if (!BuildConfig.DEBUG) {
        return ""
    }
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = Firebase.auth
    val currentUser = auth.currentUser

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

    val jsonString = formatFirestoreDiagnostic(
        rootError = rootError,
        operationType = operationType,
        path = path,
        authInfoJson = authInfoJson
    )
    val firestoreException = rootError as? FirebaseFirestoreException
    val message = rootError.message.orEmpty()
    if (firestoreException?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION ||
        message.contains("index", ignoreCase = true)
    ) {
        Log.w(
            "FirestoreError",
            "Firestore index/precondition warning at path='$path': Deploy firestore.indexes.json or follow console index link. Details=$jsonString"
        )
    }
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
