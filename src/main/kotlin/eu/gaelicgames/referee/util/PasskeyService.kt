package eu.gaelicgames.referee.util

import com.yubico.webauthn.AssertionRequest
import com.yubico.webauthn.CredentialRepository
import com.yubico.webauthn.FinishAssertionOptions
import com.yubico.webauthn.FinishRegistrationOptions
import com.yubico.webauthn.RegisteredCredential
import com.yubico.webauthn.RelyingParty
import com.yubico.webauthn.StartAssertionOptions
import com.yubico.webauthn.StartRegistrationOptions
import com.yubico.webauthn.data.AuthenticatorSelectionCriteria
import com.yubico.webauthn.data.AuthenticatorTransport
import com.yubico.webauthn.data.ByteArray as YubicoByteArray
import com.yubico.webauthn.data.PublicKeyCredential
import com.yubico.webauthn.data.PublicKeyCredentialCreationOptions
import com.yubico.webauthn.data.PublicKeyCredentialDescriptor
import com.yubico.webauthn.data.RelyingPartyIdentity
import com.yubico.webauthn.data.ResidentKeyRequirement
import com.yubico.webauthn.data.UserIdentity
import com.yubico.webauthn.data.UserVerificationRequirement
import eu.gaelicgames.referee.data.PasskeyChallenge
import eu.gaelicgames.referee.data.PasskeyChallengeType
import eu.gaelicgames.referee.data.PasskeyChallenges
import eu.gaelicgames.referee.data.PasskeyCredential
import eu.gaelicgames.referee.data.PasskeyCredentials
import eu.gaelicgames.referee.data.User
import eu.gaelicgames.referee.data.UserRole
import eu.gaelicgames.referee.data.Users
import eu.gaelicgames.referee.data.api.PasskeyChallengeResponseDEO
import eu.gaelicgames.referee.data.api.PasskeyDEO
import eu.gaelicgames.referee.data.api.PasskeyLoginFinishDEO
import eu.gaelicgames.referee.data.api.PasskeyRegistrationFinishDEO
import eu.gaelicgames.referee.data.api.fromPasskeyCredential
import eu.gaelicgames.referee.plugins.AuthenticationException
import org.jetbrains.exposed.sql.lowerCase
import org.jetbrains.exposed.sql.transactions.TransactionManager
import org.jetbrains.exposed.sql.transactions.transaction
import java.security.SecureRandom
import java.time.LocalDateTime
import java.util.Optional
import java.util.UUID

class ExposedCredentialRepository : CredentialRepository {

    private fun <T> inTransaction(block: () -> T): T {
        val current = TransactionManager.currentOrNull()
        return if (current != null && !current.connection.isClosed) {
            block()
        } else {
            transaction(DatabaseHandler.db) { block() }
        }
    }

    private fun parseTransports(raw: String?): Optional<Set<AuthenticatorTransport>> {
        if (raw.isNullOrBlank()) {
            return Optional.empty()
        }
        val parsed = raw.split(",")
            .mapNotNull { value ->
                val trimmed = value.trim()
                if (trimmed.isEmpty()) null
                else runCatching { AuthenticatorTransport.of(trimmed) }.getOrNull()
            }
            .toSet()
        return if (parsed.isEmpty()) Optional.empty() else Optional.of(parsed)
    }

    override fun getCredentialIdsForUsername(username: String): Set<PublicKeyCredentialDescriptor> = inTransaction {
        val user = User.find { Users.mail.lowerCase() eq username.lowercase() }.firstOrNull()
            ?: return@inTransaction emptySet()
        PasskeyCredential.find { PasskeyCredentials.user eq user.id }
            .map { cred ->
                val builder = PublicKeyCredentialDescriptor.builder()
                    .id(YubicoByteArray.fromBase64Url(cred.credentialId))
                parseTransports(cred.transports).ifPresent { builder.transports(it) }
                builder.build()
            }
            .toSet()
    }

    override fun getUserHandleForUsername(username: String): Optional<YubicoByteArray> = inTransaction {
        val user = User.find { Users.mail.lowerCase() eq username.lowercase() }.firstOrNull()
        Optional.ofNullable(user?.webAuthnUserHandle?.let { YubicoByteArray.fromBase64Url(it) })
    }

    override fun getUsernameForUserHandle(userHandle: YubicoByteArray): Optional<String> = inTransaction {
        val user = User.find { Users.webAuthnUserHandle eq userHandle.base64Url }.firstOrNull()
        Optional.ofNullable(user?.mail)
    }

    override fun lookup(credentialId: YubicoByteArray, userHandle: YubicoByteArray): Optional<RegisteredCredential> =
        inTransaction {
            val cred = PasskeyCredential.find { PasskeyCredentials.credentialId eq credentialId.base64Url }
                .firstOrNull() ?: return@inTransaction Optional.empty()
            if (cred.user.webAuthnUserHandle != userHandle.base64Url) {
                return@inTransaction Optional.empty()
            }
            Optional.of(
                RegisteredCredential.builder()
                    .credentialId(credentialId)
                    .userHandle(userHandle)
                    .publicKeyCose(YubicoByteArray.fromBase64Url(cred.publicKeyCose))
                    .signatureCount(cred.signatureCount)
                    .build()
            )
        }

    override fun lookupAll(credentialId: YubicoByteArray): Set<RegisteredCredential> = inTransaction {
        val cred = PasskeyCredential.find { PasskeyCredentials.credentialId eq credentialId.base64Url }
            .firstOrNull() ?: return@inTransaction emptySet()
        val handle = cred.user.webAuthnUserHandle ?: return@inTransaction emptySet()
        setOf(
            RegisteredCredential.builder()
                .credentialId(credentialId)
                .userHandle(YubicoByteArray.fromBase64Url(handle))
                .publicKeyCose(YubicoByteArray.fromBase64Url(cred.publicKeyCose))
                .signatureCount(cred.signatureCount)
                .build()
        )
    }
}

class PasskeyService(private val relyingParty: RelyingParty) {

    companion object {
        private val secureRandom = SecureRandom()
        private val challengeTtlMinutes = 5L
        private val blockedLoginRoles = setOf(
            UserRole.INACTIVE,
            UserRole.WAITING_FOR_ACTIVATION,
            UserRole.CCC_WAITING_FOR_ACTIVATION
        )

        val defaultInstance: PasskeyService by lazy { createDefault() }

        fun createDefault(): PasskeyService {
            return create(
                rpId = GGERefereeConfig.webAuthnRpId,
                rpName = GGERefereeConfig.webAuthnRpName,
                origins = GGERefereeConfig.webAuthnOrigins
            )
        }

        fun create(rpId: String, rpName: String, origins: Set<String>): PasskeyService {
            val rpIdentity = RelyingPartyIdentity.builder()
                .id(rpId)
                .name(rpName)
                .build()
            val rp = RelyingParty.builder()
                .identity(rpIdentity)
                .credentialRepository(ExposedCredentialRepository())
                .origins(origins)
                .allowOriginPort(false)
                .allowUntrustedAttestation(true)
                .validateSignatureCounter(true)
                .build()
            return PasskeyService(rp)
        }
    }

    private fun ensureUserHandleInTransaction(user: User): YubicoByteArray {
        val existing = user.webAuthnUserHandle
        if (!existing.isNullOrBlank()) {
            return YubicoByteArray.fromBase64Url(existing)
        }
        val bytes = kotlin.ByteArray(32)
        secureRandom.nextBytes(bytes)
        val handle = YubicoByteArray(bytes)
        user.webAuthnUserHandle = handle.base64Url
        return handle
    }

    suspend fun startRegistration(userId: Long): Result<PasskeyChallengeResponseDEO> {
        return lockedTransaction {
            val user = User.findById(userId)
                ?: return@lockedTransaction Result.failure(NoSuchElementException("User with id $userId not found"))
            val userHandle = ensureUserHandleInTransaction(user)
            val displayName = "${user.firstName} ${user.lastName}".trim().ifBlank { user.mail }
            val startOptions = StartRegistrationOptions.builder()
                .user(
                    UserIdentity.builder()
                        .name(user.mail)
                        .displayName(displayName)
                        .id(userHandle)
                        .build()
                )
                .authenticatorSelection(
                    AuthenticatorSelectionCriteria.builder()
                        .residentKey(ResidentKeyRequirement.REQUIRED)
                        .userVerification(UserVerificationRequirement.PREFERRED)
                        .build()
                )
                .build()
            val creationOptions = relyingParty.startRegistration(startOptions)
            val challengeUuid = UUID.randomUUID()
            PasskeyChallenge.new {
                challengeId = challengeUuid
                type = PasskeyChallengeType.REGISTRATION
                this.user = user
                requestJson = creationOptions.toJson()
                expiresAt = LocalDateTime.now().plusMinutes(challengeTtlMinutes)
            }
            Result.success(
                PasskeyChallengeResponseDEO(
                    challengeId = challengeUuid.toString(),
                    optionsJson = creationOptions.toCredentialsCreateJson()
                )
            )
        }
    }

    @Suppress("DEPRECATION")
    suspend fun finishRegistration(userId: Long, deo: PasskeyRegistrationFinishDEO): Result<PasskeyDEO> {
        val challengeUuid = runCatching { UUID.fromString(deo.challengeId) }
            .getOrElse { return Result.failure(IllegalArgumentException("Invalid challenge id")) }

        val requestOptions = lockedTransaction {
            val challenge = PasskeyChallenge.find { PasskeyChallenges.challengeId eq challengeUuid }.firstOrNull()
                ?: return@lockedTransaction Result.failure(IllegalArgumentException("Registration challenge not found"))
            val ownerId = challenge.user?.id?.value
            val isRegistration = challenge.type == PasskeyChallengeType.REGISTRATION
            val isExpired = !challenge.expiresAt.isAfter(LocalDateTime.now())
            val json = challenge.requestJson
            // Consume challenge immediately (single-use anti-replay)
            challenge.delete()
            if (!isRegistration || ownerId != userId) {
                return@lockedTransaction Result.failure(IllegalArgumentException("Registration challenge does not match user"))
            }
            if (isExpired) {
                return@lockedTransaction Result.failure(IllegalArgumentException("Registration challenge has expired"))
            }
            runCatching { PublicKeyCredentialCreationOptions.fromJson(json) }
        }.getOrElse { return Result.failure(it) }

        val pkc = runCatching {
            PublicKeyCredential.parseRegistrationResponseJson(deo.credentialJson)
        }.getOrElse {
            return Result.failure(IllegalArgumentException("Invalid passkey registration payload: ${it.message}", it))
        }

        return lockedTransaction {
            val registrationResult = runCatching {
                relyingParty.finishRegistration(
                    FinishRegistrationOptions.builder()
                        .request(requestOptions)
                        .response(pkc)
                        .build()
                )
            }.getOrElse {
                return@lockedTransaction Result.failure(IllegalArgumentException("Passkey registration failed: ${it.message}", it))
            }

            val label = deo.name.trim().ifBlank { "Passkey" }.take(100)
            val transportsString = registrationResult.keyId.transports
                .map { set -> set.joinToString(",") { it.id } }
                .orElse(null)
                ?.take(255)
            val flags = pkc.response.parsedAuthenticatorData.flags
            val aaguidHex = registrationResult.aaguid.hex

            val user = User.findById(userId)
                ?: return@lockedTransaction Result.failure(NoSuchElementException("User with id $userId not found"))
            val saved = PasskeyCredential.new {
                this.user = user
                credentialId = registrationResult.keyId.id.base64Url
                publicKeyCose = registrationResult.publicKeyCose.base64Url
                signatureCount = registrationResult.signatureCount
                name = label
                transports = transportsString
                backupEligible = flags.BE
                backupState = flags.BS
                aaguid = aaguidHex
                createdAt = LocalDateTime.now()
                lastUsedAt = null
            }
            Result.success(PasskeyDEO.fromPasskeyCredential(saved))
        }
    }

    suspend fun startLogin(): Result<PasskeyChallengeResponseDEO> {
        return lockedTransaction {
            val assertionRequest = relyingParty.startAssertion(
                StartAssertionOptions.builder()
                    .userVerification(UserVerificationRequirement.PREFERRED)
                    .build()
            )
            val challengeUuid = UUID.randomUUID()
            PasskeyChallenge.new {
                challengeId = challengeUuid
                type = PasskeyChallengeType.AUTHENTICATION
                user = null
                requestJson = assertionRequest.toJson()
                expiresAt = LocalDateTime.now().plusMinutes(challengeTtlMinutes)
            }
            Result.success(
                PasskeyChallengeResponseDEO(
                    challengeId = challengeUuid.toString(),
                    optionsJson = assertionRequest.toCredentialsGetJson()
                )
            )
        }
    }

    @Suppress("DEPRECATION")
    suspend fun finishLogin(deo: PasskeyLoginFinishDEO): Result<User> {
        val challengeUuid = runCatching { UUID.fromString(deo.challengeId) }
            .getOrElse { return Result.failure(IllegalArgumentException("Invalid challenge id")) }

        val assertionRequest = lockedTransaction {
            val challenge = PasskeyChallenge.find { PasskeyChallenges.challengeId eq challengeUuid }.firstOrNull()
                ?: return@lockedTransaction Result.failure(AuthenticationException("Authentication challenge not found"))
            val isAuthentication = challenge.type == PasskeyChallengeType.AUTHENTICATION
            val isExpired = !challenge.expiresAt.isAfter(LocalDateTime.now())
            val json = challenge.requestJson
            // Consume challenge immediately (single-use anti-replay)
            challenge.delete()
            if (!isAuthentication) {
                return@lockedTransaction Result.failure(AuthenticationException("Invalid challenge type"))
            }
            if (isExpired) {
                return@lockedTransaction Result.failure(AuthenticationException("Authentication challenge has expired"))
            }
            runCatching { AssertionRequest.fromJson(json) }
        }.getOrElse { return Result.failure(it) }

        val pkc = runCatching {
            PublicKeyCredential.parseAssertionResponseJson(deo.credentialJson)
        }.getOrElse {
            return Result.failure(AuthenticationException("Invalid passkey assertion payload: ${it.message}"))
        }

        return lockedTransaction {
            val assertionResult = runCatching {
                relyingParty.finishAssertion(
                    FinishAssertionOptions.builder()
                        .request(assertionRequest)
                        .response(pkc)
                        .build()
                )
            }.getOrElse {
                return@lockedTransaction Result.failure(AuthenticationException("Passkey verification failed: ${it.message}"))
            }

            if (!assertionResult.isSuccess) {
                return@lockedTransaction Result.failure(AuthenticationException("Passkey verification failed"))
            }

            val userHandleBase64 = assertionResult.credential.userHandle.base64Url
            val credentialIdBase64 = assertionResult.credential.credentialId.base64Url
            val flags = pkc.response.parsedAuthenticatorData.flags

            val user = User.find { Users.webAuthnUserHandle eq userHandleBase64 }.firstOrNull()
                ?: return@lockedTransaction Result.failure(AuthenticationException("User not found for passkey"))
            if (user.role in blockedLoginRoles) {
                return@lockedTransaction Result.failure(AuthenticationException("Account is inactive or not yet activated"))
            }
            val credential = PasskeyCredential.find { PasskeyCredentials.credentialId eq credentialIdBase64 }
                .firstOrNull()
                ?: return@lockedTransaction Result.failure(AuthenticationException("Passkey credential not found"))
            credential.signatureCount = assertionResult.signatureCount
            credential.backupState = flags.BS
            credential.lastUsedAt = LocalDateTime.now()
            Result.success(user)
        }
    }
}
