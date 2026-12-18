package eu.gaelicgames.referee.plugins

import eu.gaelicgames.referee.data.ApiError
import eu.gaelicgames.referee.data.PasskeyChallenge
import eu.gaelicgames.referee.data.PasskeyChallengeType
import eu.gaelicgames.referee.data.PasskeyChallenges
import eu.gaelicgames.referee.data.PasskeyCredential
import eu.gaelicgames.referee.data.Session
import eu.gaelicgames.referee.data.User
import eu.gaelicgames.referee.data.UserRole
import eu.gaelicgames.referee.data.api.DeletePasskeyDEO
import eu.gaelicgames.referee.data.api.NewApiTokenDEO
import eu.gaelicgames.referee.data.api.PasskeyChallengeResponseDEO
import eu.gaelicgames.referee.data.api.PasskeyDEO
import eu.gaelicgames.referee.data.api.PasskeyLoginFinishDEO
import eu.gaelicgames.referee.data.api.PasskeyLoginResponseDEO
import eu.gaelicgames.referee.data.api.PasskeyRegistrationFinishDEO
import eu.gaelicgames.referee.data.api.RefereeWithRoleDEO
import eu.gaelicgames.referee.data.api.RenamePasskeyDEO
import eu.gaelicgames.referee.data.api.TestHelper
import eu.gaelicgames.referee.data.api.createInDatabase
import eu.gaelicgames.referee.plugins.routing.adminPasskeyManagementRouting
import eu.gaelicgames.referee.plugins.routing.createAndSetUserSession
import eu.gaelicgames.referee.plugins.routing.passkeyAuthRouting
import eu.gaelicgames.referee.plugins.routing.passkeyManagementRouting
import eu.gaelicgames.referee.plugins.routing.refereeApiRouting
import eu.gaelicgames.referee.services.CleanExpiredDataService
import eu.gaelicgames.referee.util.PasskeyService
import eu.gaelicgames.referee.util.TestWebAuthnAuthenticator
import eu.gaelicgames.referee.util.lockedTransaction
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.resources.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.util.UUID

class PasskeyAuthTest {

    companion object {
        private const val TEST_RP_ID = "localhost"
        private const val TEST_RP_NAME = "GGE Test RP"
        private const val TEST_ORIGIN = "http://localhost:8080"

        @JvmStatic
        @BeforeAll
        fun setUp() {
            TestHelper.setupDatabase()
        }

        @JvmStatic
        @AfterAll
        fun tearDownAll() {
            TestHelper.tearDownDatabase()
        }
    }

    private val json = Json { ignoreUnknownKeys = true }

    private fun newTestPasskeyService(): PasskeyService {
        return PasskeyService.create(
            rpId = TEST_RP_ID,
            rpName = TEST_RP_NAME,
            origins = setOf(TEST_ORIGIN)
        )
    }

    private fun Application.testModule(passkeyService: PasskeyService = newTestPasskeyService()) {
        install(Resources)
        install(StatusPages) {
            exception<AuthenticationException> { call, _ ->
                call.respond(HttpStatusCode.Unauthorized)
            }
            exception<AuthorizationException> { call, _ ->
                call.respond(HttpStatusCode.Forbidden)
            }
        }
        configureSerialization()
        configureSecurity()
        routing {
            passkeyAuthRouting(passkeyService)
            post("/test-login/{userId}") {
                val userId = call.parameters["userId"]!!.toLong()
                val user = lockedTransaction { User.findById(userId)!! }
                call.createAndSetUserSession(user)
                call.respond(HttpStatusCode.OK)
            }
            authenticate("auth-session") {
                passkeyManagementRouting(passkeyService)
            }
            authenticate("auth-session", "auth-jwt", "auth-api-token") {
                refereeApiRouting()
            }
            authenticate("admin-session") {
                adminPasskeyManagementRouting()
            }
        }
    }

    private suspend fun createUser(mail: String, role: UserRole = UserRole.REFEREE): User {
        return lockedTransaction {
            User.newWithPassword("Test", "User", mail, "secret123", role)
        }
    }

    private suspend fun ApplicationTestBuilder.sessionCookieFor(user: User): String {
        val response = client.post("/test-login/${user.id.value}")
        assertEquals(HttpStatusCode.OK, response.status)
        val setCookie = response.headers.getAll(HttpHeaders.SetCookie)?.firstOrNull()
        assertNotNull(setCookie, "Expected Set-Cookie header on test login")
        return setCookie!!.substringBefore(";")
    }

    private suspend fun ApplicationTestBuilder.registerPasskeyViaHttp(
        cookie: String,
        authenticator: TestWebAuthnAuthenticator,
        name: String = "Test Key",
        backupEligible: Boolean = false,
        backupState: Boolean = false,
        initialSignCount: Int = 0
    ): PasskeyDEO {
        val startResp = client.post("/api/passkey/register/start") {
            header(HttpHeaders.Cookie, cookie)
            contentType(ContentType.Application.Json)
            setBody("{}")
        }
        assertEquals(HttpStatusCode.OK, startResp.status)
        val challengeResp = json.decodeFromString<PasskeyChallengeResponseDEO>(startResp.bodyAsText())
        val challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(challengeResp.optionsJson)
        val regJson = authenticator.createRegistrationJson(
            challenge = challenge,
            origin = TEST_ORIGIN,
            rpId = TEST_RP_ID,
            backupEligible = backupEligible,
            backupState = backupState,
            initialSignCount = initialSignCount
        )
        val finishResp = client.post("/api/passkey/register/finish") {
            header(HttpHeaders.Cookie, cookie)
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    PasskeyRegistrationFinishDEO(
                        challengeId = challengeResp.challengeId,
                        name = name,
                        credentialJson = regJson
                    )
                )
            )
        }
        assertEquals(HttpStatusCode.OK, finishResp.status)
        return json.decodeFromString(finishResp.bodyAsText())
    }

    @Test
    fun `full passkey registration and discoverable login sets working session cookie`() = runBlocking {
        val user = createUser("passkey-e2e@test.de", UserRole.REFEREE)
        val authenticator = TestWebAuthnAuthenticator()

        testApplication {
            application { testModule() }
            val cookie = sessionCookieFor(user)

            val created = registerPasskeyViaHttp(
                cookie = cookie,
                authenticator = authenticator,
                name = "MacBook Touch ID",
                initialSignCount = 1
            )
            assertEquals("MacBook Touch ID", created.name)
            assertNull(created.lastUsedAt)

            val storedHandle = lockedTransaction { User.findById(user.id)!!.webAuthnUserHandle }
            assertNotNull(storedHandle)

            val loginStart = client.post("/api/passkey/login/start") {
                contentType(ContentType.Application.Json)
                setBody("{}")
            }
            assertEquals(HttpStatusCode.OK, loginStart.status)
            val loginChallenge = json.decodeFromString<PasskeyChallengeResponseDEO>(loginStart.bodyAsText())
            val challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(loginChallenge.optionsJson)

            val assertionJson = authenticator.createAssertionJson(
                challenge = challenge,
                origin = TEST_ORIGIN,
                userHandleBase64Url = storedHandle!!,
                rpId = TEST_RP_ID,
                nextSignCount = 2
            )

            val loginFinish = client.post("/api/passkey/login/finish") {
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        PasskeyLoginFinishDEO(
                            challengeId = loginChallenge.challengeId,
                            credentialJson = assertionJson
                        )
                    )
                )
            }
            assertEquals(HttpStatusCode.OK, loginFinish.status)
            val loginBody = json.decodeFromString<PasskeyLoginResponseDEO>(loginFinish.bodyAsText())
            assertTrue(loginBody.success)
            assertEquals("/", loginBody.redirectUrl)

            val authCookie = loginFinish.headers.getAll(HttpHeaders.SetCookie)
                ?.firstOrNull()
                ?.substringBefore(";")
            assertNotNull(authCookie)

            val sessionResp = client.get("/api/session") {
                header(HttpHeaders.Cookie, authCookie!!)
            }
            assertEquals(HttpStatusCode.OK, sessionResp.status)
            val me = json.decodeFromString<RefereeWithRoleDEO>(sessionResp.bodyAsText())
            assertEquals(user.id.value, me.id)
            assertEquals("passkey-e2e@test.de", me.mail)

            val myListResp = client.get("/api/passkey/my") {
                header(HttpHeaders.Cookie, authCookie)
            }
            val list = json.decodeFromString<List<PasskeyDEO>>(myListResp.bodyAsText())
            assertEquals(1, list.size)
            assertNotNull(list.first().lastUsedAt)
        }
    }

    @Test
    fun `challenge replay and cross-user registration challenges are rejected`() = runBlocking {
        val userA = createUser("passkey-replay-a@test.de")
        val userB = createUser("passkey-replay-b@test.de")
        val authenticator = TestWebAuthnAuthenticator()

        testApplication {
            application { testModule() }
            val cookieA = sessionCookieFor(userA)
            val cookieB = sessionCookieFor(userB)

            // Cross-user registration attempt
            val startResp = client.post("/api/passkey/register/start") {
                header(HttpHeaders.Cookie, cookieA)
                contentType(ContentType.Application.Json)
                setBody("{}")
            }
            val challengeResp = json.decodeFromString<PasskeyChallengeResponseDEO>(startResp.bodyAsText())
            val challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(challengeResp.optionsJson)
            val regJson = authenticator.createRegistrationJson(challenge = challenge, origin = TEST_ORIGIN)

            val crossUserFinish = client.post("/api/passkey/register/finish") {
                header(HttpHeaders.Cookie, cookieB)
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        PasskeyRegistrationFinishDEO(challengeResp.challengeId, "Cross", regJson)
                    )
                )
            }
            val crossErr = json.decodeFromString<ApiError>(crossUserFinish.bodyAsText())
            assertTrue(crossErr.message.contains("does not match user"))

            // Reusing the already-consumed challengeId also fails
            val replayRegFinish = client.post("/api/passkey/register/finish") {
                header(HttpHeaders.Cookie, cookieA)
                contentType(ContentType.Application.Json)
                setBody(
                    json.encodeToString(
                        PasskeyRegistrationFinishDEO(challengeResp.challengeId, "Replay", regJson)
                    )
                )
            }
            val replayRegErr = json.decodeFromString<ApiError>(replayRegFinish.bodyAsText())
            assertTrue(replayRegErr.message.contains("not found"))

            // Register legitimately and test login challenge replay
            registerPasskeyViaHttp(cookieA, authenticator, name = "Replay Login Key")
            val handleA = lockedTransaction { User.findById(userA.id)!!.webAuthnUserHandle!! }

            val loginStart = client.post("/api/passkey/login/start") {
                contentType(ContentType.Application.Json)
                setBody("{}")
            }
            val loginChallenge = json.decodeFromString<PasskeyChallengeResponseDEO>(loginStart.bodyAsText())
            val assertionJson = authenticator.createAssertionJson(
                challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(loginChallenge.optionsJson),
                origin = TEST_ORIGIN,
                userHandleBase64Url = handleA
            )
            val firstLogin = client.post("/api/passkey/login/finish") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(PasskeyLoginFinishDEO(loginChallenge.challengeId, assertionJson)))
            }
            assertTrue(json.decodeFromString<PasskeyLoginResponseDEO>(firstLogin.bodyAsText()).success)

            val replayLogin = client.post("/api/passkey/login/finish") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(PasskeyLoginFinishDEO(loginChallenge.challengeId, assertionJson)))
            }
            val replayErr = json.decodeFromString<ApiError>(replayLogin.bodyAsText())
            assertEquals("notAuthorized", replayErr.error.name.lowercase().let {
                if (it == "not_authorized") "notAuthorized" else it
            })
        }
    }

    @Test
    fun `tampered signature, wrong origin, and cloned signatureCount are rejected while synced 0-to-0 succeeds`() = runBlocking {
        val user = createUser("passkey-security@test.de")
        val hardwareAuth = TestWebAuthnAuthenticator()
        val syncedAuth = TestWebAuthnAuthenticator()
        val service = newTestPasskeyService()

        testApplication {
            application { testModule(service) }
            val cookie = sessionCookieFor(user)

            registerPasskeyViaHttp(cookie, hardwareAuth, name = "Hardware Key", initialSignCount = 5)
            val syncedDeo = registerPasskeyViaHttp(
                cookie,
                syncedAuth,
                name = "iCloud Passkey",
                backupEligible = true,
                backupState = true,
                initialSignCount = 0
            )
            assertTrue(syncedDeo.backupEligible)
            assertTrue(syncedDeo.backupState)

            val handle = lockedTransaction { User.findById(user.id)!!.webAuthnUserHandle!! }

            // 1. Tampered signature rejected
            val c1 = service.startLogin().getOrThrow()
            val badSigJson = hardwareAuth.createAssertionJson(
                challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(c1.optionsJson),
                origin = TEST_ORIGIN,
                userHandleBase64Url = handle,
                nextSignCount = 6,
                tamperSignature = true
            )
            assertTrue(service.finishLogin(PasskeyLoginFinishDEO(c1.challengeId, badSigJson)).isFailure)

            // 2. Wrong origin rejected
            val c2 = service.startLogin().getOrThrow()
            val wrongOriginJson = hardwareAuth.createAssertionJson(
                challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(c2.optionsJson),
                origin = "https://evil.example.com",
                userHandleBase64Url = handle,
                nextSignCount = 6
            )
            assertTrue(service.finishLogin(PasskeyLoginFinishDEO(c2.challengeId, wrongOriginJson)).isFailure)

            // 3. Cloned authenticator (counter rollback 5 -> 3) rejected
            val c3 = service.startLogin().getOrThrow()
            val clonedJson = hardwareAuth.createAssertionJson(
                challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(c3.optionsJson),
                origin = TEST_ORIGIN,
                userHandleBase64Url = handle,
                nextSignCount = 3
            )
            assertTrue(service.finishLogin(PasskeyLoginFinishDEO(c3.challengeId, clonedJson)).isFailure)

            // 4. Cloud-synced passkey (counter 0 -> 0) succeeds
            val c4 = service.startLogin().getOrThrow()
            val syncedJson = syncedAuth.createAssertionJson(
                challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(c4.optionsJson),
                origin = TEST_ORIGIN,
                userHandleBase64Url = handle,
                nextSignCount = 0,
                backupEligible = true,
                backupState = true
            )
            val syncedRes = service.finishLogin(PasskeyLoginFinishDEO(c4.challengeId, syncedJson))
            assertTrue(syncedRes.isSuccess)
        }
    }

    @Test
    fun `email update preserves passkey login and inactive or unactivated users are rejected`() = runBlocking {
        val user = createUser("passkey-email-old@test.de", UserRole.REFEREE)
        val authenticator = TestWebAuthnAuthenticator()
        val service = newTestPasskeyService()

        testApplication {
            application { testModule(service) }
            val cookie = sessionCookieFor(user)
            registerPasskeyViaHttp(cookie, authenticator, name = "Email Test Key")
            val handle = lockedTransaction { User.findById(user.id)!!.webAuthnUserHandle!! }

            // Update email address
            lockedTransaction {
                User.findById(user.id)!!.mail = "passkey-email-new@test.de"
            }

            val c1 = service.startLogin().getOrThrow()
            val a1 = authenticator.createAssertionJson(
                challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(c1.optionsJson),
                origin = TEST_ORIGIN,
                userHandleBase64Url = handle
            )
            assertTrue(service.finishLogin(PasskeyLoginFinishDEO(c1.challengeId, a1)).isSuccess)

            // Reject INACTIVE, WAITING_FOR_ACTIVATION, CCC_WAITING_FOR_ACTIVATION
            for (blockedRole in listOf(
                UserRole.INACTIVE,
                UserRole.WAITING_FOR_ACTIVATION,
                UserRole.CCC_WAITING_FOR_ACTIVATION
            )) {
                lockedTransaction { User.findById(user.id)!!.role = blockedRole }
                val cBlocked = service.startLogin().getOrThrow()
                val aBlocked = authenticator.createAssertionJson(
                    challenge = TestWebAuthnAuthenticator.extractChallengeFromOptionsJson(cBlocked.optionsJson),
                    origin = TEST_ORIGIN,
                    userHandleBase64Url = handle
                )
                val res = service.finishLogin(PasskeyLoginFinishDEO(cBlocked.challengeId, aBlocked))
                assertTrue(res.isFailure, "Expected failure for role $blockedRole")
            }
        }
    }

    @Test
    fun `ownership, session-only boundary vs api token, and admin passkey management`() = runBlocking {
        val owner = createUser("passkey-owner@test.de", UserRole.REFEREE)
        val otherUser = createUser("passkey-other@test.de", UserRole.REFEREE)
        val admin = createUser("passkey-admin@test.de", UserRole.ADMIN)
        val apiToken = NewApiTokenDEO(name = "passkey test token", expiresInDays = 7)
            .createInDatabase(admin)
            .getOrThrow()
        val authenticator = TestWebAuthnAuthenticator()

        testApplication {
            application { testModule() }
            val ownerCookie = sessionCookieFor(owner)
            val otherCookie = sessionCookieFor(otherUser)
            val adminCookie = sessionCookieFor(admin)

            val passkey = registerPasskeyViaHttp(ownerCookie, authenticator, name = "Original Name")

            // Other user cannot rename or delete owner's passkey
            val renameByOther = client.post("/api/passkey/rename") {
                header(HttpHeaders.Cookie, otherCookie)
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(RenamePasskeyDEO(passkey.id, "Hacked")))
            }
            assertNotNull(runCatching { json.decodeFromString<ApiError>(renameByOther.bodyAsText()) }.getOrNull())

            val deleteByOther = client.post("/api/passkey/delete") {
                header(HttpHeaders.Cookie, otherCookie)
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(DeletePasskeyDEO(passkey.id)))
            }
            assertNotNull(runCatching { json.decodeFromString<ApiError>(deleteByOther.bodyAsText()) }.getOrNull())

            // Owner can rename
            val renameByOwner = client.post("/api/passkey/rename") {
                header(HttpHeaders.Cookie, ownerCookie)
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(RenamePasskeyDEO(passkey.id, "Work Laptop")))
            }
            val renamed = json.decodeFromString<PasskeyDEO>(renameByOwner.bodyAsText())
            assertEquals("Work Laptop", renamed.name)

            // API token cannot access session-only passkey endpoints
            val apiTokenMyResp = client.get("/api/passkey/my") {
                header(HttpHeaders.Authorization, "Bearer ${apiToken.token}")
            }
            assertFalse(apiTokenMyResp.status == HttpStatusCode.OK && apiTokenMyResp.bodyAsText().startsWith("["))

            val apiTokenAdminResp = client.get("/api/passkey/user/${owner.id.value}") {
                header(HttpHeaders.Authorization, "Bearer ${apiToken.token}")
            }
            assertFalse(apiTokenAdminResp.status == HttpStatusCode.OK && apiTokenAdminResp.bodyAsText().startsWith("["))

            // Non-admin session cannot access admin passkey endpoints
            val nonAdminListResp = client.get("/api/passkey/user/${owner.id.value}") {
                header(HttpHeaders.Cookie, otherCookie)
            }
            assertFalse(nonAdminListResp.bodyAsText().trimStart().startsWith("["))

            // Admin can list and delete owner's passkey
            val adminListResp = client.get("/api/passkey/user/${owner.id.value}") {
                header(HttpHeaders.Cookie, adminCookie)
            }
            assertEquals(HttpStatusCode.OK, adminListResp.status)
            val adminList = json.decodeFromString<List<PasskeyDEO>>(adminListResp.bodyAsText())
            assertEquals(1, adminList.size)
            assertEquals("Work Laptop", adminList.first().name)

            val adminDeleteResp = client.post("/api/passkey/admin/delete") {
                header(HttpHeaders.Cookie, adminCookie)
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(DeletePasskeyDEO(passkey.id)))
            }
            assertEquals(HttpStatusCode.OK, adminDeleteResp.status)
            val remaining = lockedTransaction { PasskeyCredential.findById(passkey.id) }
            assertNull(remaining)
        }
    }

    @Test
    fun `expired passkey challenges are rejected and cleaned up by CleanExpiredDataService`() = runBlocking {
        val service = newTestPasskeyService()
        val expiredUuid = UUID.randomUUID()
        val validUuid = UUID.randomUUID()
        val sampleChallenge = service.startLogin().getOrThrow()
        val sampleRequestJson = lockedTransaction {
            val existing = PasskeyChallenge.find {
                PasskeyChallenges.challengeId eq UUID.fromString(sampleChallenge.challengeId)
            }.first()
            val jsonStr = existing.requestJson
            existing.delete()

            PasskeyChallenge.new {
                challengeId = expiredUuid
                type = PasskeyChallengeType.AUTHENTICATION
                user = null
                requestJson = jsonStr
                expiresAt = LocalDateTime.now().minusMinutes(1)
            }
            PasskeyChallenge.new {
                challengeId = validUuid
                type = PasskeyChallengeType.AUTHENTICATION
                user = null
                requestJson = jsonStr
                expiresAt = LocalDateTime.now().plusMinutes(5)
            }
            jsonStr
        }
        assertTrue(sampleRequestJson.isNotBlank())

        // Attempting login with expired challenge fails
        val auth = TestWebAuthnAuthenticator()
        val dummyAssertion = auth.createAssertionJson("dummy", TEST_ORIGIN, "dW5rbm93bg")
        val expiredFinish = service.finishLogin(PasskeyLoginFinishDEO(expiredUuid.toString(), dummyAssertion))
        assertTrue(expiredFinish.isFailure)

        // Recreate an expired challenge and verify CleanExpiredDataService purges only expired rows
        val expiredCleanupUuid = UUID.randomUUID()
        lockedTransaction {
            PasskeyChallenge.new {
                challengeId = expiredCleanupUuid
                type = PasskeyChallengeType.AUTHENTICATION
                user = null
                requestJson = sampleRequestJson
                expiresAt = LocalDateTime.now().minusMinutes(2)
            }
        }
        CleanExpiredDataService(CoroutineScope(Dispatchers.Default)).runCycle()

        lockedTransaction {
            assertNull(PasskeyChallenge.find { PasskeyChallenges.challengeId eq expiredCleanupUuid }.firstOrNull())
            assertNotNull(PasskeyChallenge.find { PasskeyChallenges.challengeId eq validUuid }.firstOrNull())
        }
    }
}
