package com.example.accounts

import android.content.Context
import com.example.R
import com.example.data.BlackseaRepository
import com.example.util.logDebugWarn
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

const val MAX_SAVED_ACCOUNTS = 5
private const val PREFS_NAME = "bsr_saved_accounts_prefs"
private const val KEY_ACCOUNTS_JSON = "saved_accounts_json"
private const val KEY_ACTIVE_UID = "active_account_uid"
private const val NAMED_APP_PREFIX = "bsr_acct_"

/**
 * Pure display metadata for a saved account on this device.
 * Never stores passwords, ID tokens, or refresh tokens — Firebase Auth's own
 * encrypted per-FirebaseApp persistence keeps every session securely on-device.
 */
data class SavedAccount(
    val uid: String,
    val email: String = "",
    val displayName: String = "",
    val username: String = "",
    val photoUrl: String = "",
    val usesDefaultApp: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis(),
    val lastUsedMs: Long = System.currentTimeMillis()
) {
    fun shortLabel(): String {
        val cleanHandle = username.trim().removePrefix("@")
        if (cleanHandle.isNotBlank()) return "@$cleanHandle"
        val cleanName = displayName.trim()
        if (cleanName.isNotBlank()) return cleanName
        val emailPrefix = email.trim().substringBefore("@")
        return emailPrefix.ifBlank { "Hesap" }
    }

    fun displayTitle(): String {
        val cleanName = displayName.trim()
        if (cleanName.isNotBlank()) return cleanName
        val cleanHandle = username.trim().removePrefix("@")
        if (cleanHandle.isNotBlank()) return "@$cleanHandle"
        return email.trim().ifBlank { "BlackSea Kullanıcısı" }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("uid", uid)
        put("email", email)
        put("displayName", displayName)
        put("username", username)
        put("photoUrl", photoUrl)
        put("usesDefaultApp", usesDefaultApp)
        put("addedAtMs", addedAtMs)
        put("lastUsedMs", lastUsedMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): SavedAccount? {
            val uid = obj.optString("uid", "").trim()
            if (uid.isBlank()) return null
            return SavedAccount(
                uid = uid,
                email = obj.optString("email", ""),
                displayName = obj.optString("displayName", ""),
                username = obj.optString("username", ""),
                photoUrl = obj.optString("photoUrl", ""),
                usesDefaultApp = obj.optBoolean("usesDefaultApp", false),
                addedAtMs = obj.optLong("addedAtMs", 0L),
                lastUsedMs = obj.optLong("lastUsedMs", 0L)
            )
        }
    }
}

sealed interface AddAccountResult {
    data class Success(val account: SavedAccount, val alreadyExisted: Boolean) : AddAccountResult
    data class LimitReached(val maxAccounts: Int) : AddAccountResult
    data class Error(val message: String, val cause: Throwable? = null) : AddAccountResult
}

/**
 * Pure JSON serialization helpers kept separate for straightforward JVM unit testing.
 */
object SavedAccountCodec {
    fun encode(accounts: List<SavedAccount>): String {
        val arr = JSONArray()
        accounts.forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    fun decode(raw: String?): List<SavedAccount> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    SavedAccount.fromJson(obj)?.let { add(it) }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Upserts [incoming] into [existing] preserving existing order (or appending) while keeping
     * [MAX_SAVED_ACCOUNTS] as a hard cap when adding a brand-new account.
     */
    fun upsert(
        existing: List<SavedAccount>,
        incoming: SavedAccount
    ): List<SavedAccount> {
        val index = existing.indexOfFirst { it.uid == incoming.uid }
        return if (index >= 0) {
            existing.toMutableList().apply {
                val prev = this[index]
                this[index] = incoming.copy(
                    addedAtMs = if (prev.addedAtMs > 0L) prev.addedAtMs else incoming.addedAtMs,
                    usesDefaultApp = prev.usesDefaultApp || incoming.usesDefaultApp
                )
            }
        } else {
            (existing + incoming).takeLast(MAX_SAVED_ACCOUNTS)
        }
    }

    fun selectFallbackActiveUid(
        remaining: List<SavedAccount>,
        preferredUid: String? = null
    ): String? {
        if (remaining.isEmpty()) return null
        if (!preferredUid.isNullOrBlank() && remaining.any { it.uid == preferredUid }) {
            return preferredUid
        }
        return remaining.maxByOrNull { it.lastUsedMs }?.uid
    }

    /**
     * Picks the next account to switch to on a double-tap of the Profile navigation item.
     * Prefers an inactive account with unread notifications; otherwise cycles round-robin
     * through [accounts]. Returns null when fewer than 2 accounts are saved.
     */
    fun selectNextQuickSwitchAccount(
        accounts: List<SavedAccount>,
        activeUid: String?,
        unreadByUid: Map<String, Int> = emptyMap()
    ): SavedAccount? {
        if (accounts.size < 2) return null
        val unreadTarget = accounts.firstOrNull { acct ->
            acct.uid != activeUid && (unreadByUid[acct.uid] ?: 0) > 0
        }
        if (unreadTarget != null) return unreadTarget

        val currentIndex = accounts.indexOfFirst { it.uid == activeUid }
        return if (currentIndex in accounts.indices) {
            accounts[(currentIndex + 1) % accounts.size]
        } else {
            accounts.firstOrNull { it.uid != activeUid }
        }
    }
}

/**
 * Coordinates multiple simultaneously signed-in Firebase accounts on a single device
 * (Instagram-style instant account switching + simultaneous multi-account notifications).
 *
 * Strategy:
 * - Legacy / first signed-in account uses the default [FirebaseApp] (`usesDefaultApp = true`)
 *   so existing users are migrated with zero re-login.
 * - Every additional account gets its own named [FirebaseApp] (`bsr_acct_<uid>`) with an
 *   isolated [FirebaseAuth] + [FirebaseFirestore] instance authenticated strictly as that UID.
 */
object MultiAccountManager {
    private const val TAG = "MultiAccountManager"

    private val initLock = Any()
    private val appCache = ConcurrentHashMap<String, FirebaseApp>()
    private val repoCache = ConcurrentHashMap<String, BlackseaRepository>()

    @Volatile
    private var initialized = false

    private val _savedAccounts = MutableStateFlow<List<SavedAccount>>(emptyList())
    val savedAccounts: StateFlow<List<SavedAccount>> = _savedAccounts.asStateFlow()

    private val _activeUid = MutableStateFlow<String?>(null)
    val activeUid: StateFlow<String?> = _activeUid.asStateFlow()

    private val _unreadByUid = MutableStateFlow<Map<String, Int>>(emptyMap())
    val unreadByUid: StateFlow<Map<String, Int>> = _unreadByUid.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext
        synchronized(initLock) {
            if (initialized) return
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val decoded = SavedAccountCodec.decode(prefs.getString(KEY_ACCOUNTS_JSON, null))
            val savedActiveUid = prefs.getString(KEY_ACTIVE_UID, null)?.trim()?.takeIf { it.isNotBlank() }

            val validAccounts = mutableListOf<SavedAccount>()
            for (acct in decoded) {
                val fbApp = resolveExistingFirebaseApp(appCtx, acct)
                val user = try {
                    fbApp?.let { FirebaseAuth.getInstance(it).currentUser }
                } catch (_: Exception) {
                    null
                }
                if (user != null && user.uid == acct.uid) {
                    validAccounts += acct.copy(
                        email = user.email?.takeIf { it.isNotBlank() } ?: acct.email,
                        displayName = acct.displayName.ifBlank { user.displayName.orEmpty() },
                        photoUrl = acct.photoUrl.ifBlank { user.photoUrl?.toString().orEmpty() }
                    )
                }
            }

            // Seamlessly adopt an already signed-in default FirebaseAuth session (zero forced re-login on upgrade).
            val defaultUser = try {
                Firebase.auth.currentUser
            } catch (_: Exception) {
                null
            }
            if (defaultUser != null && validAccounts.none { it.uid == defaultUser.uid }) {
                val migrated = SavedAccount(
                    uid = defaultUser.uid,
                    email = defaultUser.email.orEmpty(),
                    displayName = defaultUser.displayName.orEmpty(),
                    photoUrl = defaultUser.photoUrl?.toString().orEmpty(),
                    usesDefaultApp = true,
                    addedAtMs = System.currentTimeMillis(),
                    lastUsedMs = System.currentTimeMillis()
                )
                validAccounts.add(0, migrated)
            }

            val resolvedActive = SavedAccountCodec.selectFallbackActiveUid(validAccounts, savedActiveUid)
            _savedAccounts.value = validAccounts
            _activeUid.value = resolvedActive
            persistLocked(appCtx, validAccounts, resolvedActive)
            initialized = true
        }
    }

    private fun resolveExistingFirebaseApp(context: Context, account: SavedAccount): FirebaseApp? {
        return try {
            if (account.usesDefaultApp) {
                FirebaseApp.getInstance()
            } else {
                val appName = namedAppName(account.uid)
                appCache[appName] ?: run {
                    val existing = FirebaseApp.getApps(context).firstOrNull { it.name == appName }
                    val app = existing ?: FirebaseApp.initializeApp(
                        context.applicationContext,
                        FirebaseApp.getInstance().options,
                        appName
                    )
                    appCache[appName] = app
                    app
                }
            }
        } catch (e: Exception) {
            logDebugWarn(TAG, "Could not resolve FirebaseApp for account ${account.uid}", e)
            null
        }
    }

    private fun getOrCreateNamedApp(context: Context, appName: String): FirebaseApp {
        appCache[appName]?.let { return it }
        synchronized(initLock) {
            appCache[appName]?.let { return it }
            val existing = FirebaseApp.getApps(context).firstOrNull { it.name == appName }
            val app = existing ?: FirebaseApp.initializeApp(
                context.applicationContext,
                FirebaseApp.getInstance().options,
                appName
            )
            appCache[appName] = app
            return app
        }
    }

    private fun namedAppName(uid: String): String {
        val safe = uid.replace(Regex("[^a-zA-Z0-9_]"), "_")
        return "$NAMED_APP_PREFIX$safe"
    }

    private fun persistLocked(
        context: Context,
        accounts: List<SavedAccount>,
        activeUid: String?
    ) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACCOUNTS_JSON, SavedAccountCodec.encode(accounts))
            .putString(KEY_ACTIVE_UID, activeUid.orEmpty())
            .apply()
    }

    fun getAccount(uid: String): SavedAccount? {
        return _savedAccounts.value.firstOrNull { it.uid == uid }
    }

    fun getActiveAccount(context: Context): SavedAccount? {
        ensureInitialized(context)
        val uid = _activeUid.value ?: return null
        return _savedAccounts.value.firstOrNull { it.uid == uid }
    }

    fun getFirebaseAppForUid(context: Context, uid: String): FirebaseApp? {
        ensureInitialized(context)
        val acct = _savedAccounts.value.firstOrNull { it.uid == uid } ?: return null
        return resolveExistingFirebaseApp(context, acct)
    }

    fun getAuthForUid(context: Context, uid: String): FirebaseAuth? {
        val app = getFirebaseAppForUid(context, uid) ?: return null
        return try {
            FirebaseAuth.getInstance(app)
        } catch (_: Exception) {
            null
        }
    }

    fun getFirebaseUserForUid(context: Context, uid: String): FirebaseUser? {
        return getAuthForUid(context, uid)?.currentUser?.takeIf { it.uid == uid }
    }

    fun getActiveAuth(context: Context): FirebaseAuth {
        ensureInitialized(context)
        val active = _activeUid.value
        if (!active.isNullOrBlank()) {
            getAuthForUid(context, active)?.let { return it }
        }
        return Firebase.auth
    }

    fun getActiveFirebaseUser(context: Context): FirebaseUser? {
        ensureInitialized(context)
        val active = _activeUid.value
        if (!active.isNullOrBlank()) {
            return getFirebaseUserForUid(context, active)
        }
        return null
    }

    fun getRepositoryForUid(context: Context, uid: String): BlackseaRepository? {
        ensureInitialized(context)
        val appCtx = context.applicationContext
        val acct = _savedAccounts.value.firstOrNull { it.uid == uid } ?: return null
        repoCache[uid]?.let { return it }
        val fbApp = resolveExistingFirebaseApp(appCtx, acct) ?: return null
        val dbId = appCtx.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(fbApp, dbId)
        val auth = FirebaseAuth.getInstance(fbApp)
        val repo = BlackseaRepository(db, auth)
        repoCache[uid] = repo
        return repo
    }

    fun getActiveRepository(context: Context): BlackseaRepository {
        ensureInitialized(context)
        val uid = _activeUid.value
        if (!uid.isNullOrBlank()) {
            getRepositoryForUid(context, uid)?.let { return it }
        }
        return BlackseaRepository(context.applicationContext)
    }

    fun getSignedInAccountsWithUsers(context: Context): List<Pair<SavedAccount, FirebaseUser>> {
        ensureInitialized(context)
        return _savedAccounts.value.mapNotNull { acct ->
            val user = getFirebaseUserForUid(context, acct.uid)
            if (user != null) acct to user else null
        }
    }

    /**
     * Registers or refreshes the currently signed-in default FirebaseAuth user in the registry
     * (used by the primary AuthScreen sign-in / auto sign-in flow).
     */
    fun registerDefaultAppCurrentUser(context: Context): SavedAccount? {
        ensureInitialized(context)
        val appCtx = context.applicationContext
        val user = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        } ?: return null

        val now = System.currentTimeMillis()
        return synchronized(initLock) {
            val prev = _savedAccounts.value.firstOrNull { it.uid == user.uid }
            val updated = SavedAccount(
                uid = user.uid,
                email = user.email.orEmpty().ifBlank { prev?.email.orEmpty() },
                displayName = prev?.displayName?.ifBlank { user.displayName.orEmpty() }
                    ?: user.displayName.orEmpty(),
                username = prev?.username.orEmpty(),
                photoUrl = prev?.photoUrl?.ifBlank { user.photoUrl?.toString().orEmpty() }
                    ?: user.photoUrl?.toString().orEmpty(),
                usesDefaultApp = true,
                addedAtMs = prev?.addedAtMs ?: now,
                lastUsedMs = now
            )
            val newList = SavedAccountCodec.upsert(_savedAccounts.value, updated)
            _savedAccounts.value = newList
            _activeUid.value = updated.uid
            persistLocked(appCtx, newList, updated.uid)
            updated
        }
    }

    /**
     * Signs in an additional Google account using a dedicated staging named [FirebaseApp],
     * then promotes it into its own permanent `bsr_acct_<uid>` session without disturbing
     * any already signed-in account.
     */
    suspend fun addAccountWithGoogleIdToken(
        context: Context,
        googleIdToken: String,
        activateImmediately: Boolean = true
    ): AddAccountResult {
        ensureInitialized(context)
        val appCtx = context.applicationContext
        val defaultApp = FirebaseApp.getInstance()
        val stagingName = "${NAMED_APP_PREFIX}staging_${System.nanoTime()}"
        var stagingApp: FirebaseApp? = null
        return try {
            stagingApp = getOrCreateNamedApp(appCtx, stagingName)
            val stagingAuth = FirebaseAuth.getInstance(stagingApp)
            val credential = GoogleAuthProvider.getCredential(googleIdToken, null)
            val authResult = stagingAuth.signInWithCredential(credential).await()
            val signedInUser = authResult.user
                ?: return AddAccountResult.Error("Google hesabı doğrulanamadı.")
            val newUid = signedInUser.uid

            val existing = _savedAccounts.value.firstOrNull { it.uid == newUid }
            if (existing == null && _savedAccounts.value.size >= MAX_SAVED_ACCOUNTS) {
                try {
                    stagingAuth.signOut()
                } catch (_: Exception) {
                }
                return AddAccountResult.LimitReached(MAX_SAVED_ACCOUNTS)
            }

            // Re-authenticate inside the deterministic permanent FirebaseApp for this UID
            // (or reuse defaultApp if this UID already lives there).
            val useDefault = existing?.usesDefaultApp == true
            val targetApp = if (useDefault) {
                defaultApp
            } else {
                getOrCreateNamedApp(appCtx, namedAppName(newUid))
            }
            val targetAuth = FirebaseAuth.getInstance(targetApp)
            val finalResult = targetAuth.signInWithCredential(credential).await()
            val finalUser = finalResult.user
                ?: return AddAccountResult.Error("Hesap oturumu başlatılamadı.")

            try {
                stagingAuth.signOut()
            } catch (_: Exception) {
            }

            val now = System.currentTimeMillis()
            val saved = synchronized(initLock) {
                val prev = _savedAccounts.value.firstOrNull { it.uid == newUid }
                val entry = SavedAccount(
                    uid = newUid,
                    email = finalUser.email.orEmpty().ifBlank { prev?.email.orEmpty() },
                    displayName = prev?.displayName?.ifBlank { finalUser.displayName.orEmpty() }
                        ?: finalUser.displayName.orEmpty(),
                    username = prev?.username.orEmpty(),
                    photoUrl = prev?.photoUrl?.ifBlank { finalUser.photoUrl?.toString().orEmpty() }
                        ?: finalUser.photoUrl?.toString().orEmpty(),
                    usesDefaultApp = useDefault,
                    addedAtMs = prev?.addedAtMs ?: now,
                    lastUsedMs = if (activateImmediately) now else (prev?.lastUsedMs ?: now)
                )
                val updatedList = SavedAccountCodec.upsert(_savedAccounts.value, entry)
                val nextActive = if (activateImmediately) newUid else _activeUid.value
                _savedAccounts.value = updatedList
                _activeUid.value = nextActive
                repoCache.remove(newUid)
                persistLocked(appCtx, updatedList, nextActive)
                entry
            }
            AddAccountResult.Success(account = saved, alreadyExisted = existing != null)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            logDebugWarn(TAG, "Failed adding Google account", e)
            AddAccountResult.Error("Hesap eklenemedi. Lütfen tekrar deneyin.", e)
        } finally {
            stagingApp?.let { app ->
                try {
                    appCache.remove(app.name)
                    app.delete()
                } catch (_: Exception) {
                }
            }
        }
    }

    /**
     * Switches active UI account instantly with zero re-login.
     * Returns true if the account exists and still has a live Firebase session.
     */
    fun switchActiveAccount(context: Context, targetUid: String): Boolean {
        ensureInitialized(context)
        val appCtx = context.applicationContext
        val acct = _savedAccounts.value.firstOrNull { it.uid == targetUid } ?: return false
        val user = getFirebaseUserForUid(appCtx, targetUid) ?: return false
        synchronized(initLock) {
            val now = System.currentTimeMillis()
            val updatedList = _savedAccounts.value.map {
                if (it.uid == targetUid) {
                    it.copy(
                        email = user.email?.takeIf { e -> e.isNotBlank() } ?: it.email,
                        lastUsedMs = now
                    )
                } else {
                    it
                }
            }
            _savedAccounts.value = updatedList
            _activeUid.value = targetUid
            persistLocked(appCtx, updatedList, targetUid)
        }
        clearUnreadForAccount(targetUid)
        return true
    }

    /**
     * Removes a single saved account from this device, unregisters its FCM token,
     * signs out only that account's [FirebaseAuth], and falls back to another saved account
     * if the removed one was active. Returns the next active UID (or null if none remain).
     */
    suspend fun removeAccount(
        context: Context,
        uid: String,
        unregisterFcm: Boolean = true
    ): String? {
        ensureInitialized(context)
        val appCtx = context.applicationContext
        val acct = _savedAccounts.value.firstOrNull { it.uid == uid }
        val repo = repoCache[uid] ?: getRepositoryForUid(appCtx, uid)
        if (unregisterFcm && repo != null) {
            try {
                repo.unregisterCurrentFcmToken(appCtx)
            } catch (_: Exception) {
            }
        }
        val nextActive = synchronized(initLock) {
            val remaining = _savedAccounts.value.filterNot { it.uid == uid }
            val next = if (_activeUid.value == uid) {
                SavedAccountCodec.selectFallbackActiveUid(remaining)
            } else {
                _activeUid.value?.takeIf { curr -> remaining.any { it.uid == curr } }
                    ?: SavedAccountCodec.selectFallbackActiveUid(remaining)
            }
            _savedAccounts.value = remaining
            _activeUid.value = next
            _unreadByUid.value = _unreadByUid.value - uid
            persistLocked(appCtx, remaining, next)
            next
        }
        val fbAuth = getAuthForUid(appCtx, uid) ?: if (acct?.usesDefaultApp == true) Firebase.auth else {
            try {
                FirebaseApp.getApps(appCtx).firstOrNull { it.name == namedAppName(uid) }?.let { FirebaseAuth.getInstance(it) }
            } catch (_: Exception) {
                null
            }
        }
        try {
            fbAuth?.signOut()
        } catch (_: Exception) {
        }
        repoCache.remove(uid)
        return nextActive
    }

    /**
     * Synchronizes the current (or refreshed) device FCM token across EVERY signed-in
     * account saved on this device so inactive accounts continue receiving instant pushes.
     */
    suspend fun syncFcmTokenForAllAccounts(
        context: Context,
        explicitToken: String? = null,
        appVersionName: String = "",
        appVersionCode: Int = 0
    ): Int {
        ensureInitialized(context)
        val appCtx = context.applicationContext
        val accounts = getSignedInAccountsWithUsers(appCtx)
        if (accounts.isEmpty()) return 0

        val sharedToken = explicitToken?.trim()?.takeIf { it.length >= 20 } ?: try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().token.await().trim()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            logDebugWarn(TAG, "Unable to retrieve device FCM token for multi-account sync", e)
            ""
        }
        if (sharedToken.length < 20) return 0

        var synced = 0
        for ((acct, _) in accounts) {
            try {
                val repo = getRepositoryForUid(appCtx, acct.uid) ?: continue
                repo.registerFcmToken(
                    context = appCtx,
                    explicitToken = sharedToken,
                    appVersionName = appVersionName,
                    appVersionCode = appVersionCode
                )
                synced++
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                logDebugWarn(TAG, "Failed syncing FCM token for account ${acct.uid}", e)
            }
        }
        return synced
    }

    fun updateAccountProfileMetadata(
        context: Context,
        uid: String,
        displayName: String,
        username: String,
        photoUrl: String,
        email: String = ""
    ) {
        ensureInitialized(context)
        val appCtx = context.applicationContext
        synchronized(initLock) {
            var changed = false
            val updated = _savedAccounts.value.map { acct ->
                if (acct.uid == uid) {
                    val nextDisplay = displayName.trim().ifBlank { acct.displayName }
                    val nextUsername = username.trim().removePrefix("@")
                    val nextPhoto = photoUrl.trim()
                    val nextEmail = email.trim().ifBlank { acct.email }
                    if (acct.displayName != nextDisplay ||
                        acct.username != nextUsername ||
                        acct.photoUrl != nextPhoto ||
                        acct.email != nextEmail
                    ) {
                        changed = true
                        acct.copy(
                            displayName = nextDisplay,
                            username = nextUsername,
                            photoUrl = nextPhoto,
                            email = nextEmail
                        )
                    } else acct
                } else acct
            }
            if (changed) {
                _savedAccounts.value = updated
                persistLocked(appCtx, updated, _activeUid.value)
            }
        }
    }

    fun setUnreadCountForAccount(uid: String, count: Int) {
        if (uid.isBlank()) return
        val safe = count.coerceAtLeast(0)
        val current = _unreadByUid.value
        if (current[uid] == safe) return
        _unreadByUid.value = if (safe == 0) current - uid else current + (uid to safe)
    }

    fun incrementUnreadForAccount(uid: String, delta: Int = 1) {
        if (uid.isBlank() || delta <= 0) return
        val current = _unreadByUid.value
        _unreadByUid.value = current + (uid to ((current[uid] ?: 0) + delta))
    }

    fun clearUnreadForAccount(uid: String) {
        if (uid.isBlank()) return
        if (_unreadByUid.value.containsKey(uid)) {
            _unreadByUid.value = _unreadByUid.value - uid
        }
    }

    fun totalUnreadForInactiveAccounts(activeUid: String?): Int {
        return _unreadByUid.value.entries
            .filter { it.key != activeUid }
            .sumOf { it.value }
    }
}
