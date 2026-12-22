package dev.apksim.composeapp

import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * SDKs ask the system from an Application's constructor and from its attachBaseContext before super's, when there is no
 * Application yet, or one with no Context in it. The package manager's `<property>` queries and the checks of a
 * permission answer there, and no second Application is made to do it. A test prepares what the next test's Application
 * does.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class BeforeApplicationTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext

  private object Next {
    @Volatile var answers: List<String>? = null
    @Volatile var made = -1
  }

  // This test's: one made before the Application is attached asks that for its AttributionSource, which fails on apksim.
  private val adapter = context.getSystemService(BluetoothManager::class.java).adapter

  private fun ask(pm: PackageManager) {
    val before = HarnessTestApplication.perApplication.size
    Next.answers = listOf<() -> Any?>(
      { pm.getProperty(NAME, context.packageName).string },
      { pm.queryApplicationProperty(NAME).map { it.string } },
      { pm.queryActivityProperty(NAME) },
      { @Suppress("MissingPermission") adapter.isDiscovering },
    ).map {
      try { it().toString() } catch (e: SecurityException) { "refused" } catch (e: Throwable) { e.toString() }
    }
    Next.made = HarnessTestApplication.perApplication.size - before
  }

  private fun check() {
    assumeTrue("a new Application started since the last test", Next.answers != null)
    val granted = InstrumentationRegistry.getArguments().getString("permissions") == "grant"
    assertEquals(listOf("of the application", "[of the application]", "[]", if (granted) "false" else "refused"), Next.answers)
    assertEquals("Applications made by asking", 0, Next.made)
    Next.answers = null
  }

  @Test
  fun a_theNextApplicationAsksInItsConstructor() {
    assumeTrue("properties are API 31's", Build.VERSION.SDK_INT >= 31)
    val pm = context.packageManager
    HarnessTestApplication.onNextConstructor = { ask(pm) }
  }

  @Test
  fun b_theConstructorWasAnswered() = check()

  @Test
  fun c_theNextApplicationAsksBeforeItIsAttached() {
    assumeTrue("properties are API 31's", Build.VERSION.SDK_INT >= 31)
    HarnessTestApplication.onNextAttach = { base -> ask(base.packageManager) }
  }

  @Test
  fun d_theApplicationWithoutAContextWasAnswered() = check()

  private companion object {
    const val NAME = "dev.apksim.composeapp.PROPERTY"
  }
}
