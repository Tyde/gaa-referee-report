package eu.gaelicgames.referee.plugins

import eu.gaelicgames.referee.data.ApiError
import eu.gaelicgames.referee.data.ApiErrorOptions
import eu.gaelicgames.referee.data.Region
import eu.gaelicgames.referee.data.User
import eu.gaelicgames.referee.data.UserRole
import eu.gaelicgames.referee.data.api.NewPasswordByTokenDEO
import eu.gaelicgames.referee.data.api.NewRefereeDEO
import eu.gaelicgames.referee.data.api.RefereeWithRoleDEO
import eu.gaelicgames.referee.data.api.SetRefereeRole
import eu.gaelicgames.referee.data.api.TestHelper
import eu.gaelicgames.referee.data.api.createInDatabase
import eu.gaelicgames.referee.data.api.updatePassword
import io.ktor.client.request.*
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test

internal fun ApplicationTestBuilder.installTestApp() {
    application {
        configureSerialization()
        configureSecurity()
        configureRouting()
    }
}

internal suspend fun ApplicationTestBuilder.loginAs(user: User): String {
    val response = client.submitForm("/login?noRedirect=true", parameters {
        append("mail", user.mail)
        append("password", "test-password")
    })
    assertEquals(HttpStatusCode.OK, response.status)
    return requireNotNull(response.headers[HttpHeaders.SetCookie]).substringBefore(';')
}

class CccRegionAssignmentTest {
    companion object {
        private lateinit var admin: User
        private var regionId = 0L

        @BeforeAll
        @JvmStatic
        fun setUp() {
            TestHelper.setupDatabase()
            admin = createUser(UserRole.ADMIN)
            regionId = transaction { Region.all().first().id.value }
        }

        @AfterAll
        @JvmStatic
        fun tearDown() = TestHelper.tearDownDatabase()

        private fun createUser(role: UserRole) = transaction {
            User.newWithPassword("Test", "User", "${role.name}@example.test", "test-password", role)
        }
    }

    private suspend fun ApplicationTestBuilder.postUser(cookie: String, action: String, json: String): String =
        client.post("/api/user/$action") {
            header(HttpHeaders.Cookie, cookie)
            contentType(ContentType.Application.Json)
            setBody(json)
        }.bodyAsText()

    @Test
    fun `the CCC region chosen at registration survives activation`() = runBlocking {
        var activationToken = ""
        val newUser = NewRefereeDEO("New", "Member", "pending@example.test", isReferee = false, cccRegionId = regionId)
        val pending = newUser.createInDatabase { _, link, _ ->
            activationToken = link.substringAfterLast('/')
        }.getOrThrow()
        assertEquals(UserRole.CCC_WAITING_FOR_ACTIVATION, pending.role)
        val activated = NewPasswordByTokenDEO(activationToken, "test-password").updatePassword().getOrThrow()
        assertEquals(UserRole.CCC, activated.role)
        assertEquals(regionId, activated.cccRegionId?.value)
    }

    @Test
    fun `admin changes apply to existing sessions and only explicit null removes the region`() = testApplication {
        installTestApp()
        val adminCookie = loginAs(admin)
        val memberCookie = loginAs(createUser(UserRole.CCC))
        suspend fun session() = Json.decodeFromString<RefereeWithRoleDEO>(
            client.get("/api/session") { header(HttpHeaders.Cookie, memberCookie) }.bodyAsText()
        )

        val member = session()
        assertNull(member.cccRegionId)
        val assigned = member.copy(cccRegionId = regionId)
        postUser(adminCookie, "update", Json.encodeToString(assigned))
        assertEquals(assigned, session())
        val response = client.get("/api/user/all") { header(HttpHeaders.Cookie, adminCookie) }
        val users = Json.decodeFromString<List<RefereeWithRoleDEO>>(response.bodyAsText())
        assertEquals(assigned, users.single { it.id == member.id })

        val invalid = member.copy(firstName = "Invalid", cccRegionId = -1L)
        val error = postUser(adminCookie, "update", Json.encodeToString(invalid))
        assertEquals(ApiErrorOptions.INSERTION_FAILED, Json.decodeFromString<ApiError>(error).error)
        assertEquals(assigned, session())

        val edited = member.copy(firstName = "Edited")
        postUser(adminCookie, "update", Json.encodeToString(edited))
        assertEquals(edited.copy(cccRegionId = regionId), session())

        val explicitNull = Json { encodeDefaults = true }.encodeToString(edited)
        postUser(memberCookie, "update_me", """{"id":${member.id},"cccRegionId":null}""")
        postUser(memberCookie, "update", explicitNull)
        assertEquals(regionId, session().cccRegionId)

        postUser(adminCookie, "update", explicitNull)
        assertEquals(edited, session())
    }

    @Test
    fun `promotion assigns a region and only leaving CCC clears it`() = testApplication {
        installTestApp()
        val cookie = loginAs(admin)
        val id = createUser(UserRole.REFEREE).id.value
        suspend fun setRole(role: UserRole, region: Long? = null): RefereeWithRoleDEO {
            val body = Json.encodeToString(SetRefereeRole(id, role, region))
            val updated = Json.decodeFromString<RefereeWithRoleDEO>(postUser(cookie, "set_role", body))
            assertEquals(role, updated.role)
            return updated
        }

        assertEquals(regionId, setRole(UserRole.REFEREE_AND_CCC, regionId).cccRegionId)
        assertEquals(regionId, setRole(UserRole.CCC).cccRegionId)
        assertNull(setRole(UserRole.REFEREE).cccRegionId)
        assertNull(transaction { User.findById(id)!!.cccRegionId })
    }
}
