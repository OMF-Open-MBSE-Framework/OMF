package com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.frameworkfixes

import org.junit.After
import org.junit.Before
import org.junit.Test
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.OMFLogger
import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.OMFNotificationManager

/**
 * A notification raised while MagicDraw starts (no main frame yet, so no windows manager) used to throw an NPE
 * in `NotificationManager` that stopped MagicDraw's start-up. OMF now keeps it and shows it once the window exists.
 *
 * The main frame exists while tests run, so the "not ready yet" state is simulated through
 * [OMFNotificationManager.isUiReady]; the agent desktop QA covers a real start-up.
 */
class T4_NotificationBeforeMainFrame : AFrameworkTestCase() {

    private val manager = OMFNotificationManager.getInstance()
    private lateinit var realUiReady: () -> Boolean

    @Before
    public override fun setUpTest() {
        super.setUpTest()
        realUiReady = manager.isUiReady
        manager.replayPending()
        manager.clearNotificationCooldown()
    }

    @After
    public override fun tearDownTest() {
        manager.isUiReady = realUiReady
        manager.replayPending()
        manager.clearNotificationCooldown()
        super.tearDownTest()
    }

    @Test
    fun testUiReadyWhileMagicDrawRuns() {
        assertTrue("the real check sees the main frame", realUiReady())
    }

    @Test
    fun testWarningBeforeTheWindowIsKeptThenShown() {
        manager.isUiReady = { false }

        OMFLogger.warnToNotification("T4: warning raised before the MagicDraw window exists")
        assertEquals("kept for later, not raised", 1, manager.pendingCount)

        manager.isUiReady = realUiReady
        onEdt { manager.replayPending() }
        assertEquals("shown once the window exists", 0, manager.pendingCount)
    }

    @Test
    fun testOnlyTheFirstNotificationsAreKept() {
        manager.isUiReady = { false }

        repeat(OMFNotificationManager.MAX_PENDING + 5) { i ->
            OMFLogger.warnToNotification("T4: warning $i raised before the MagicDraw window exists")
        }
        assertEquals(OMFNotificationManager.MAX_PENDING, manager.pendingCount)
    }

    @Test
    fun testANewNotificationShowsTheKeptOnesFirst() {
        manager.isUiReady = { false }
        OMFLogger.warnToNotification("T4: kept warning")

        manager.isUiReady = realUiReady
        onEdt { OMFLogger.infoToNotification("T4: first notification once the window exists") }
        assertEquals(0, manager.pendingCount)
    }
}
