package com.xuanhong.whale

import android.os.Build
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import com.xuanhong.whale.data.SettingsStore
import com.xuanhong.whale.data.ThemeStyle

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
class SmokeTest {

    @Test
    fun activity_launches_without_crash() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        assertNotNull(controller.get())
    }

    @Test
    fun settings_store_roundtrip() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = SettingsStore(ctx)
        assertNotNull(store.state.value)
        store.update { it.copy(theme = ThemeStyle.GEMINI, model = "test-model") }
        assert(store.state.value.theme == ThemeStyle.GEMINI)
        assert(store.state.value.model == "test-model")
    }
}
