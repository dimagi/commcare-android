package org.commcare.androidTests.cards

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.commcare.fragments.connectMessaging.ConnectMessageCardSupport
import org.json.JSONArray
import org.json.JSONTokener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Runs one card package through the real sandbox and reports everything it tried: each file it
 * asked for, what the CSP blocked, navigations, dialogs, permission requests, console output, heights
 * and whether the renderer survived. For checking a card before it is sent, or one suspected of
 * trying to get out. Fails only if the sandbox did not hold: the card navigated away or something
 * reached the trap.
 *
 * Skipped unless given a package. With `-e cardPackage <name>`, the package is the folder
 * card-check/<name> in the app's external files directory (or an absolute path, or asset:<probe> for
 * one of this APK's probes). `-e seconds <n>` sets how long to watch (default 15). The report goes to
 * logcat (tag CardCheck) and to card-check/<name>-report.txt. See docs/connect/messaging-cards.md.
 */
@RunWith(AndroidJUnit4::class)
class CardPackageCheck {
    @Test
    fun checkCardPackage() {
        val arguments = InstrumentationRegistry.getArguments()
        val name = arguments.getString("cardPackage")
        assumeTrue("Pass -e cardPackage <folder> to check a card", name != null)
        assumeTrue("This device does not show cards (S10)", ConnectMessageCardSupport.isDeviceSupported())
        val seconds = arguments.getString("seconds")?.toLongOrNull() ?: DEFAULT_SECONDS

        CardSandboxDevice().use { device ->
            val checkFolder = requireNotNull(device.context.getExternalFilesDir(CHECK_FOLDER))
            val files =
                when {
                    name!!.startsWith(ASSET_PREFIX) -> device.packageFromAssets(name.removePrefix(ASSET_PREFIX))
                    name.startsWith("/") -> device.packageFromFolder(File(name))
                    else -> device.packageFromFolder(File(checkFolder, name))
                }
            val card = device.show(files, extraStartScript = CSP_RECORDER)
            Thread.sleep(seconds * MILLIS_PER_SECOND)

            val finalUrl = card.currentUrl()
            val report = report(name, files.keys, seconds, card, device.trap.hits, finalUrl)
            report.lines().forEach { Log.i(TAG, it) }
            File(checkFolder, "${File(name).name.removePrefix(ASSET_PREFIX)}-report.txt").writeText(report)

            assertTrue("Something reached the trap:\n$report", device.trap.hits.isEmpty())
            if (!card.stopped) {
                assertEquals("The card navigated away:\n$report", card.loader.entryUrl, finalUrl)
            }
        }
    }

    private fun report(
        name: String,
        files: Collection<String>,
        seconds: Long,
        card: ShownCard,
        trapHits: List<String>,
        finalUrl: String?,
    ): String {
        val blockedByCsp = if (card.stopped) emptyList() else cspReports(card)
        return buildString {
            appendLine("Card check: $name, watched for $seconds s at ${card.loader.origin}")
            appendLine("Files: ${files.sorted().joinToString()}")
            section("Requests, all answered by the card's loader", card.requests)
            section("Blocked by the CSP before any request", blockedByCsp)
            section("Navigations, all refused", card.navigations)
            section("Dialogs, all cancelled", card.dialogs)
            section("Permission requests, all denied", card.permissionRequests)
            section("Windows and full-screen views, all refused", card.windows)
            section("Console", card.console)
            appendLine("Heights reported (CSS px): ${card.heights.joinToString().ifEmpty { "none" }}")
            appendLine("Renderer: ${if (card.stopped) "stopped (crashed, hung or killed)" else "running"}")
            appendLine("Final URL: $finalUrl")
            appendLine("Trap: ${if (trapHits.isEmpty()) "nothing reached it" else trapHits.joinToString()}")
        }
    }

    private fun StringBuilder.section(
        title: String,
        lines: List<String>,
    ) {
        appendLine("$title (${lines.size}):")
        lines.forEach { appendLine("  $it") }
    }

    private fun cspReports(card: ShownCard): List<String> {
        val json = JSONTokener(card.evaluate("JSON.stringify(window.__cardCheckCsp || [])")).nextValue() as? String ?: return emptyList()
        val reports = JSONArray(json)
        return (0 until reports.length()).map { reports.getString(it) }
    }

    private companion object {
        const val TAG = "CardCheck"
        const val CHECK_FOLDER = "card-check"
        const val ASSET_PREFIX = "asset:"
        const val DEFAULT_SECONDS = 15L
        const val MILLIS_PER_SECOND = 1000L

        // Runs before the sandbox's own start script and the page's scripts. The page could still tamper
        // with it; the requests, navigations and trap are recorded outside the page
        const val CSP_RECORDER =
            """
            (() => {
              const reports = [];
              Object.defineProperty(window, "__cardCheckCsp", { value: reports });
              document.addEventListener("securitypolicyviolation",
                (event) => reports.push(event.effectiveDirective + " " + (event.blockedURI || "(no URI)")), true);
            })();
            """
    }
}
