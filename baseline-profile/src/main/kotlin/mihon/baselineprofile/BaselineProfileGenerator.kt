package mihon.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        rule.collect(TARGET_PACKAGE_NAME) {
            pressHome()
            startActivityAndWait()

            device.waitAndClickAny("Pembaruan", "Updates")
            device.waitForIdle()

            device.waitAndClickAny("Riwayat", "History")
            device.waitForIdle()

            device.waitAndClickAny("Jelajahi", "Jelajah", "Browse")
            device.waitForIdle()
            device.waitAndClickAny("Ekstensi", "Extensions")
            device.waitForIdle()

            device.waitAndClickAny("Lainnya", "More")
            device.waitForIdle()
        }
    }
}

private fun UiDevice.waitAndClickAny(vararg labels: String) {
    val deadline = System.currentTimeMillis() + 30_000
    while (System.currentTimeMillis() < deadline) {
        for (label in labels) {
            val target = findObject(By.text(label))
            if (target != null) {
                target.click()
                return
            }
        }
        wait(Until.findObject(By.text(labels.first())), 1_000)
    }
}
