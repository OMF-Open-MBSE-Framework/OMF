package com.samares_engineering.omf.omf_example_plugin.test.suites.testcases.frameworkfixes

import com.nomagic.magicdraw.core.Project
import com.nomagic.magicdraw.openapi.uml.SessionManager
import com.nomagic.magicdraw.tests.MagicDrawTestCase
import com.nomagic.uml2.ext.magicdraw.classes.mdkernel.Package
import org.junit.Before
import javax.swing.SwingUtilities

/**
 * Base of the tests that check OMF framework behaviour directly (no model comparison). JUnit 4: MagicDrawTestCase
 * has no @Before of its own, so [setUpTest] carries it; each test is a public @Test method, run by [com.samares_engineering.omf.omf_example_plugin.test.suites.batches.FrameworkFixesBatch].
 */
abstract class AFrameworkTestCase : MagicDrawTestCase() {

    @Before
    public override fun setUpTest() {
        setSkipMemoryTest(true)
        super.setUpTest()
    }

    /** Runs [block] on the Swing thread and returns its result: the containment tree and actions live there. */
    protected fun <T> onEdt(block: () -> T): T {
        if (SwingUtilities.isEventDispatchThread()) return block()
        var result: Result<T>? = null
        SwingUtilities.invokeAndWait { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    /** Creates a package named [name] directly under the project's model, in its own session. */
    protected fun createPackage(project: Project, name: String): Package = onEdt {
        SessionManager.getInstance().createSession(project, "Create $name")
        try {
            project.elementsFactory.createPackageInstance().apply {
                this.name = name
                owner = project.primaryModel
            }
        } finally {
            SessionManager.getInstance().closeSession(project)
        }
    }
}
