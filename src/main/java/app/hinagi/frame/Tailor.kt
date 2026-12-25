/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.frame

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceFragmentCompat
import androidx.recyclerview.widget.RecyclerView
import app.hinagi.ui.Look
import app.hinagi.ui.currentLook
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import mozilla.components.support.base.log.logger.Logger
import mozilla.components.support.ktx.android.view.setNavigationBarColorCompat
import org.mozilla.fenix.HomeActivity
import org.mozilla.fenix.R
import org.mozilla.fenix.ext.components
import org.mozilla.fenix.share.ShareFragment

/**
 * Fits the screens and dialogs that Firefox brings along to the look of the Space in front.
 *
 * What it draws with Compose takes its colours from the theme. This takes care of everything else: the colours of the
 * older screens, cards for the settings, and sheets that float as cards.
 */
class Tailor(private val activity: HomeActivity) : FragmentManager.FragmentLifecycleCallbacks() {
    private val spaces = activity.components.spaces
    private val isPrivate = activity.browsingModeManager.mode.isPrivate

    private val look: Look
        get() = activity.currentLook(isPrivate)

    init {
        activity.supportFragmentManager.registerFragmentLifecycleCallbacks(this, true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !isPrivate) lendColors()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun lendColors() {
        // Without them these screens are only less colourful.
        val colors =
            runCatching { InterfaceColors(activity.resources).apply { wear(look) } }
                .onFailure { Logger.error("Could not lend colours to the interface", it) }
                .getOrNull() ?: return
        // The window took its ground from the theme before. Custom tabs keep it, all others get that of the shell.
        activity.window.setBackgroundDrawableResource(R.color.fx_mobile_surface)
        activity.window.setNavigationBarColorCompat(look.panel.toArgb())
        activity.lifecycleScope.launch {
            spaces.state
                .map { it.active.field }
                .distinctUntilChanged()
                .drop(1)
                .collectLatest {
                    // Not while one Space moves in for another. No screen needs them right then.
                    delay(SETTLED)
                    colors.wear(look)
                }
        }
    }

    override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
        if (f is PreferenceFragmentCompat) f.groupOnCards(look)
        for (list in LISTS) {
            v.findViewById<RecyclerView>(list)?.putRowsOnCards(look) { adapter?.getItemViewType(it) !in NO_ROWS }
        }
        // The share screen is as large as the window, and has a sheet of its own.
        if (f is ShareFragment) v.findViewById<View>(R.id.sharingLayout).floatAsCard(look)
    }

    /** The window of a dialog is there by now, but has not been drawn yet. */
    override fun onFragmentStarted(fm: FragmentManager, f: Fragment) {
        (f as? DialogFragment)?.dialog?.floatAsCard(look)
    }

    private companion object {
        const val SETTLED = 400L

        /** Lists in the settings that are no settings themselves. */
        val LISTS = listOf(R.id.exceptions_list, R.id.exceptions, R.id.credit_cards_list, R.id.locale_list)

        /** What stands above and below the sites in a list of exceptions. */
        val NO_ROWS =
            listOf(
                R.layout.exceptions_description,
                R.layout.delete_exceptions_button,
                R.layout.delete_logins_exceptions_button,
            )
    }
}
