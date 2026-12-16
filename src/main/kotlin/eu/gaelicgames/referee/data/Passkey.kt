package eu.gaelicgames.referee.data

import org.jetbrains.exposed.dao.LongEntity
import org.jetbrains.exposed.dao.LongEntityClass
import org.jetbrains.exposed.dao.id.EntityID
import org.jetbrains.exposed.dao.id.LongIdTable
import org.jetbrains.exposed.sql.javatime.datetime

enum class PasskeyChallengeType {
    REGISTRATION,
    AUTHENTICATION
}

object PasskeyCredentials : LongIdTable("passkey_credentials") {
    val user = reference("user", Users)
    val credentialId = varchar("credential_id", 1024).uniqueIndex()
    val publicKeyCose = text("public_key_cose")
    val signatureCount = long("signature_count").default(0)
    val name = varchar("name", 100)
    val transports = varchar("transports", 255).nullable()
    val backupEligible = bool("backup_eligible").default(false)
    val backupState = bool("backup_state").default(false)
    val aaguid = varchar("aaguid", 64).nullable()
    val createdAt = datetime("created_at")
    val lastUsedAt = datetime("last_used_at").nullable()
}

class PasskeyCredential(id: EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<PasskeyCredential>(PasskeyCredentials)
    var user by User referencedOn PasskeyCredentials.user
    var credentialId by PasskeyCredentials.credentialId
    var publicKeyCose by PasskeyCredentials.publicKeyCose
    var signatureCount by PasskeyCredentials.signatureCount
    var name by PasskeyCredentials.name
    var transports by PasskeyCredentials.transports
    var backupEligible by PasskeyCredentials.backupEligible
    var backupState by PasskeyCredentials.backupState
    var aaguid by PasskeyCredentials.aaguid
    var createdAt by PasskeyCredentials.createdAt
    var lastUsedAt by PasskeyCredentials.lastUsedAt
}

object PasskeyChallenges : LongIdTable("passkey_challenges") {
    val challengeId = uuid("challenge_id").uniqueIndex()
    val type = enumeration("type", PasskeyChallengeType::class)
    val user = reference("user", Users).nullable()
    val requestJson = text("request_json")
    val expiresAt = datetime("expires_at")
}

class PasskeyChallenge(id: EntityID<Long>) : LongEntity(id) {
    companion object : LongEntityClass<PasskeyChallenge>(PasskeyChallenges)
    var challengeId by PasskeyChallenges.challengeId
    var type by PasskeyChallenges.type
    var user by User optionalReferencedOn PasskeyChallenges.user
    var requestJson by PasskeyChallenges.requestJson
    var expiresAt by PasskeyChallenges.expiresAt
}
