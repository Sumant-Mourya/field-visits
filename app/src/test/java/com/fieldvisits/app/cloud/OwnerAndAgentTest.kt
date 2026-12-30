package com.fieldvisits.app.cloud

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fieldvisits.app.FieldVisitsApp
import com.fieldvisits.app.account.Member
import com.fieldvisits.app.account.Role
import com.fieldvisits.app.account.Session
import com.fieldvisits.app.data.Outcome
import com.fieldvisits.app.data.Visit
import com.fieldvisits.app.data.VisitLocation
import com.fieldvisits.app.sync.FirestoreVisitApi
import com.fieldvisits.app.sync.ServerException
import com.fieldvisits.app.team.DayRange
import com.fieldvisits.app.team.PhotoSize
import com.fieldvisits.app.team.flagged
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The app's own code, from signing up to the owner's screen, against the real rules. */
@RunWith(AndroidJUnit4::class)
@Config(application = TestApp::class)
class OwnerAndAgentTest {

    private val app: FieldVisitsApp = ApplicationProvider.getApplicationContext()
    private val accounts get() = app.container.accounts
    private val team get() = app.container.team
    private val today = DayRange.day(LocalDate.now())

    @Before
    fun emptyServer() = TestServer.requireEmptyServer()

    private suspend fun startCompany(): Member {
        accounts.signUp("owner@example.com", PASSWORD)
        app.waitFor<Session.NoTeam>()
        accounts.startCompany("Olive Owner", "Acme Foods")
        return app.waitFor<Session.SignedIn>().member
    }

    /** An owner with one agent, who then signs in with what the owner chose for them. */
    private suspend fun signInAsNewAgent(): Member {
        val owner = startCompany()
        assertEquals(Role.OWNER, owner.role)
        accounts.addAgent(owner, "Asha Rao", "asha@example.com", PASSWORD)
        assertEquals("the owner is still signed in", owner, accounts.member)
        switchTo("asha")
        return app.waitFor<Session.SignedIn>().member
    }

    private suspend fun switchTo(email: String) {
        accounts.signOut()
        app.waitFor<Session.SignedOut>()
        accounts.signIn("$email@example.com", PASSWORD)
    }

    @Test
    fun `a visit logged by an agent reaches the owner, once, with its photo`() = onPhone {
        val agent = signInAsNewAgent()
        assertEquals(Role.AGENT, agent.role)
        val photo = app.newPhoto()
        val place = VisitLocation(28.6315, 77.2167, accuracyMeters = 6f, capturedAt = System.currentTimeMillis())
        val visit = app.container.repository.logVisit("Verma Stores", Outcome.ORDER_PLACED, "12 cases", photo.path, place)

        assertEquals(1, app.container.syncEngine.syncPending().synced)
        assertEquals(0, app.container.repository.countNotSynced())
        // The reply to an upload got lost, so the phone sends it again.
        FirestoreVisitApi(app.container.cloud, member = { accounts.member }).upload(visit)
        assertEquals("the agent's own history", listOf(visit.id), team.visits(agent, today).first { !it.fromPhone }.items.map { it.id })

        switchTo("owner")
        val owner = app.waitFor<Session.SignedIn>().member
        val seen = team.visits(owner, today).first { !it.fromPhone }.items.single()
        assertEquals("Asha Rao", seen.agentName)
        assertEquals("12 cases", seen.note)
        assertEquals(visit.createdAt, seen.loggedAt)
        val shop = team.shops(owner.companyId).first { it.isNotEmpty() }.single()
        assertEquals("the first visit placed the shop", seen.place, shop.place)
        assertTrue("nothing suspicious", listOf(seen).flagged(listOf(shop)).isEmpty())
        val full = app.container.cloudPhotos.file(owner.companyId, visit.id, PhotoSize.FULL)!!
        assertArrayEquals("the photo arrives untouched", photo.readBytes(), full.readBytes())
        val thumb = app.container.cloudPhotos.file(owner.companyId, visit.id, PhotoSize.THUMB)!!
        assertTrue("the thumbnail is small: ${thumb.length()}", thumb.length() in 1..20_000)
    }

    @Test
    fun `a removed agent is locked out until let back in`() = onPhone {
        val agent = signInAsNewAgent()

        switchTo("owner")
        val owner = app.waitFor<Session.SignedIn>().member
        assertEquals(listOf("Asha Rao"), team.agents(owner.companyId).first { it.isNotEmpty() }.map { it.name })
        team.removeAgent(agent.uid)

        switchTo("asha")
        assertEquals("Asha Rao", app.waitFor<Session.Removed>().member.name)
        val place = VisitLocation(28.6, 77.2, accuracyMeters = 6f, capturedAt = 1)
        val visit = Visit(
            id = "sneaky", shopName = "Verma Stores", outcome = Outcome.NO_ORDER, note = "", photoPath = app.newPhoto().path,
            location = place, createdAt = System.currentTimeMillis(), agentId = agent.uid,
        )
        try {
            FirestoreVisitApi(app.container.cloud, member = { agent }).upload(visit)
            fail("the server accepted a visit from a removed agent")
        } catch (e: ServerException) {
            assertTrue(e.isPermanent)
        }

        switchTo("owner")
        app.waitFor<Session.SignedIn>()
        team.letBackIn(agent.uid)
        switchTo("asha")
        assertEquals(Role.AGENT, app.waitFor<Session.SignedIn>().member.role)
    }

    @Test
    fun `deleting the owner's account deletes the company and everyone's place in it`() = onPhone {
        signInAsNewAgent()
        val place = VisitLocation(28.6, 77.2, accuracyMeters = 6f, capturedAt = 1)
        app.container.repository.logVisit("Verma Stores", Outcome.FOLLOW_UP, "", app.newPhoto().path, place)
        app.container.syncEngine.syncPending()

        switchTo("owner")
        val owner = app.waitFor<Session.SignedIn>().member
        try {
            accounts.deleteAccount("not the password")
            fail("deleted with a wrong password")
        } catch (e: Exception) {
            assertEquals("The email or password isn't right", e.userMessage())
        }
        app.container.deleteAccount(owner, PASSWORD)
        app.waitFor<Session.SignedOut>()

        listOf("companies", "users", "companies/${owner.companyId}/visits", "companies/${owner.companyId}/shops").forEach {
            assertFalse("$it is empty", TestServer.contentsOf(it).contains("\"name\""))
        }
        accounts.signIn("asha@example.com", PASSWORD)
        app.waitFor<Session.NoTeam>()
        Unit
    }

    @Test
    fun `adding an agent again is safe, and nobody can be taken from another company`() = onPhone {
        val owner = startCompany()
        // As when the signal goes before the reply arrives, and the owner taps the button again.
        repeat(2) { accounts.addAgent(owner, "Asha Rao", "asha@example.com", PASSWORD) }
        assertEquals(listOf("Asha Rao"), team.agents(owner.companyId).first { it.isNotEmpty() }.map { it.name })

        accounts.signOut()
        app.waitFor<Session.SignedOut>()
        accounts.signUp("rival@example.com", PASSWORD)
        app.waitFor<Session.NoTeam>()
        accounts.startCompany("Rita Rival", "Other Foods")
        val rival = app.waitFor<Session.SignedIn>().member
        for (password in listOf("not-her-password", PASSWORD)) {
            try {
                accounts.addAgent(rival, "Asha Rao", "asha@example.com", password)
                fail("took an agent from another company")
            } catch (e: Exception) {
                assertEquals("This email already has an account. Use a different one.", e.userMessage())
            }
        }
        switchTo("asha")
        assertEquals(owner.companyId, app.waitFor<Session.SignedIn>().member.companyId)
    }

    private companion object {
        const val PASSWORD = "test-password-1"
    }
}
