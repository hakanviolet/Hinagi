/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.update

import android.content.Context
import androidx.fragment.app.FragmentActivity
import androidx.preference.SwitchPreferenceCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mozilla.fenix.R
import org.mozilla.fenix.components.Components
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.settings.SettingsFragment
import org.mozilla.fenix.settings.requirePreference
import org.robolectric.Robolectric

/** The settings of Firefox store their switches elsewhere, unless told otherwise. */
@RunWith(AndroidJUnit4::class)
class SwitchTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val updates =
        Updates(
            preferences = context.getSharedPreferences("updates", Context.MODE_PRIVATE),
            repository = "someone/browser",
            installed = "0.1.6",
            client = { error("Nothing to ask here") },
            now = { 0 },
        )

    private fun switch(): SwitchPreferenceCompat {
        val screen = SettingsFragment()
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).create().get()
        activity.supportFragmentManager.beginTransaction().add(screen, "settings").commitNow()
        screen.setupUpdates(updates)
        return screen.requirePreference(R.string.pref_key_hinagi_updates)
    }

    @Before
    fun setUp() {
        mockkStatic("org.mozilla.fenix.ext.ContextKt")
        val components = mockk<Components>(relaxed = true)
        every { components.core.client } returns mockk(relaxed = true)
        every { components.core.store.state.translationEngine } returns mockk(relaxed = true)
        every { any<Context>().components } returns components
    }

    @After fun tearDown() = unmockkStatic("org.mozilla.fenix.ext.ContextKt")

    @Test
    fun `the switch turns the question off and on`() {
        val switch = switch()
        assertTrue(switch.isChecked)
        switch.performClick()
        assertFalse(updates.isOn)

        val later = switch()
        assertFalse(later.isChecked)
        later.performClick()
        assertTrue(updates.isOn)
    }
}
