package eu.gaelicgames.referee.data.api

import eu.gaelicgames.referee.data.PasskeyCredential
import eu.gaelicgames.referee.data.PasskeyCredentials
import eu.gaelicgames.referee.plugins.AuthorizationException
import eu.gaelicgames.referee.util.lockedTransaction
import org.jetbrains.exposed.sql.SortOrder

fun PasskeyDEO.Companion.fromPasskeyCredential(credential: PasskeyCredential): PasskeyDEO {
    val transportList = credential.transports
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotEmpty() }
        ?: emptyList()
    return PasskeyDEO(
        id = credential.id.value,
        name = credential.name,
        createdAt = credential.createdAt.toString(),
        lastUsedAt = credential.lastUsedAt?.toString(),
        backupEligible = credential.backupEligible,
        backupState = credential.backupState,
        transports = transportList
    )
}

suspend fun listPasskeysForUser(userId: Long): List<PasskeyDEO> {
    return lockedTransaction {
        PasskeyCredential.find { PasskeyCredentials.user eq userId }
            .orderBy(PasskeyCredentials.createdAt to SortOrder.DESC)
            .map { PasskeyDEO.fromPasskeyCredential(it) }
    }
}

suspend fun RenamePasskeyDEO.renameForUser(userId: Long): Result<PasskeyDEO> {
    val trimmed = name.trim()
    if (trimmed.isBlank()) {
        return Result.failure(IllegalArgumentException("Passkey name must not be blank"))
    }
    if (trimmed.length > 100) {
        return Result.failure(IllegalArgumentException("Passkey name must be at most 100 characters"))
    }
    val passkeyId = id
    return lockedTransaction {
        val cred = PasskeyCredential.findById(passkeyId)
            ?: return@lockedTransaction Result.failure(NoSuchElementException("Passkey with id $passkeyId not found"))
        if (cred.user.id.value != userId) {
            return@lockedTransaction Result.failure(AuthorizationException("You do not own this passkey"))
        }
        cred.name = trimmed
        Result.success(PasskeyDEO.fromPasskeyCredential(cred))
    }
}

suspend fun DeletePasskeyDEO.deleteForUser(userId: Long): Result<DeletePasskeyDEO> {
    val passkeyId = id
    return lockedTransaction {
        val cred = PasskeyCredential.findById(passkeyId)
            ?: return@lockedTransaction Result.failure(NoSuchElementException("Passkey with id $passkeyId not found"))
        if (cred.user.id.value != userId) {
            return@lockedTransaction Result.failure(AuthorizationException("You do not own this passkey"))
        }
        cred.delete()
        Result.success(DeletePasskeyDEO(passkeyId))
    }
}

suspend fun DeletePasskeyDEO.deleteAsAdmin(): Result<DeletePasskeyDEO> {
    val passkeyId = id
    return lockedTransaction {
        val cred = PasskeyCredential.findById(passkeyId)
            ?: return@lockedTransaction Result.failure(NoSuchElementException("Passkey with id $passkeyId not found"))
        cred.delete()
        Result.success(DeletePasskeyDEO(passkeyId))
    }
}
