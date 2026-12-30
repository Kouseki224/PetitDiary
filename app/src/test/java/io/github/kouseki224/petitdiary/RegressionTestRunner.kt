package io.github.kouseki224.petitdiary

import java.io.PrintWriter
import org.junit.platform.engine.discovery.DiscoverySelectors
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder
import org.junit.platform.launcher.core.LauncherFactory
import org.junit.platform.launcher.listeners.SummaryGeneratingListener

object RegressionTestRunner {
    @JvmStatic
    fun main(args: Array<String>) {
        val pkg = args.firstOrNull() ?: "io.github.kouseki224.petitdiary"
        val request = LauncherDiscoveryRequestBuilder.request()
            .selectors(DiscoverySelectors.selectPackage(pkg))
            .build()
        val launcher = LauncherFactory.create()
        val listener = SummaryGeneratingListener()
        launcher.registerTestExecutionListeners(listener)
        launcher.execute(request)
        val out = PrintWriter(System.out, true)
        val summary = listener.summary
        summary.printTo(out)
        summary.printFailuresTo(out)
        if (summary.testsFoundCount == 0L || summary.testsFailedCount > 0L || summary.failures.isNotEmpty()) {
            kotlin.system.exitProcess(1)
        }
    }
}
