package app.brickcraft.companion

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NoReportingTest {
    /** ONNX Runtime brings a provider that starts sending usage data to Microsoft whenever the app opens. */
    @Test fun the_recognition_library_does_not_start_its_usage_reporting() {
        val c = ApplicationProvider.getApplicationContext<android.app.Application>()
        val all = c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_PROVIDERS).providers.orEmpty().map { it.name }
        assertEquals(emptyList<String>(), all.filter { it.startsWith("ai.onnxruntime") })
    }
}
