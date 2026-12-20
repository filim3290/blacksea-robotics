package com.example.membership

import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Read-only client repository for `account_memberships/{userId}`.
 *
 * Security design:
 * - Normal clients can ONLY observe their own membership record.
 * - There are intentionally NO create/update/delete methods on the client so no user can ever
 *   self-assign or spoof a PLUS/PRO membership.
 * - Missing documents or read errors safely fall back to `AccountMembership.freeFor(userId)`.
 */
class MembershipRepository(
    private val firestore: FirebaseFirestore
) {
    companion object {
        const val COLLECTION_ACCOUNT_MEMBERSHIPS = "account_memberships"
    }

    fun observeAccountMembership(userId: String): Flow<AccountMembership> {
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) {
            return flowOf(AccountMembership.freeFor(""))
        }
        val path = "$COLLECTION_ACCOUNT_MEMBERSHIPS/$cleanUid"
        return firestore.collection(COLLECTION_ACCOUNT_MEMBERSHIPS)
            .document(cleanUid)
            .snapshots()
            .map { snapshot ->
                parseAccountMembershipSnapshot(snapshot, cleanUid)
            }
            .catch { error ->
                if (error is CancellationException) throw error
                handleFirestoreError(error, OperationType.GET, path)
                emit(AccountMembership.freeFor(cleanUid))
            }
    }

    private fun parseAccountMembershipSnapshot(
        snapshot: DocumentSnapshot,
        fallbackUserId: String
    ): AccountMembership {
        if (!snapshot.exists()) {
            return AccountMembership.freeFor(fallbackUserId)
        }
        return runCatching {
            snapshot.toObject(AccountMembership::class.java)?.let { doc ->
                if (doc.userId.isBlank()) doc.copy(userId = fallbackUserId) else doc
            } ?: AccountMembership.freeFor(fallbackUserId)
        }.getOrElse {
            AccountMembership.freeFor(fallbackUserId)
        }
    }
}
