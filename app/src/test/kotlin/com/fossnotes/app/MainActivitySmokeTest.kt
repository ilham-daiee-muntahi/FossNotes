package com.fossnotes.app

import android.os.Looper
import android.view.View
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = FossNotesApp::class, qualifiers = "w1280dp-h800dp-land")
class MainActivitySmokeTest {

    @Test
    fun mainActivity_bootsWithHiltInLandscapeTabletModeWithoutCrash() {
        val uncaught = java.util.concurrent.CopyOnWriteArrayList<Throwable>()
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.add(e) }
        try {
            val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
            val activity = controller.get()
            val root = activity.window.decorView
            repeat(20) {
                Thread.sleep(25)
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(32))
                root.measure(
                    View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY),
                )
                root.layout(0, 0, 2560, 1600)
            }
            if (uncaught.isNotEmpty()) throw AssertionError("Uncaught: ${uncaught.first()}", uncaught.first())
            assertThat(activity.isFinishing).isFalse()
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(prev)
        }
    }
}
