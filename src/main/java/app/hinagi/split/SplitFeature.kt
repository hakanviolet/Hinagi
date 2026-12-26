/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.split

import android.graphics.Rect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toComposeIntRect
import androidx.compose.ui.unit.IntRect
import androidx.core.view.isVisible
import app.hinagi.ui.isSecureIfKnown
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import mozilla.components.browser.state.action.EngineAction
import mozilla.components.browser.state.selector.findTab
import mozilla.components.browser.state.selector.selectedTab
import mozilla.components.browser.state.state.BrowserState
import mozilla.components.browser.state.store.BrowserStore
import mozilla.components.concept.engine.EngineSession
import mozilla.components.feature.tabs.TabsUseCases
import org.mozilla.fenix.databinding.FragmentBrowserBinding
import org.mozilla.fenix.theme.FirefoxTheme

/**
 * Shows the partner of the selected tab next to it, if it has one.
 *
 * @param onChange Called when the window has been split or is whole again.
 */
class SplitFeature(
    private val splits: Splits,
    private val store: BrowserStore,
    private val tabs: TabsUseCases,
    private val binding: FragmentBrowserBinding,
    private val onChange: () -> Unit,
) {
    private data class Partner(
        val tabId: String,
        val session: EngineSession?,
        val isCrashed: Boolean,
        val url: String,
        val isSecure: Boolean?,
        val split: Split,
    )

    private val panes = binding.engineView as Panes
    private val refreshSign = RefreshSign(binding.swipeRefresh, panes)
    private var partner by mutableStateOf<Partner?>(null)
    private var places by mutableStateOf<Pair<IntRect, IntRect>?>(null)
    private var hasLayer = false

    fun start(scope: CoroutineScope) {
        panes.onReach = { partner?.let { tabs.selectTab(it.tabId) } }
        panes.onArrange = ::arrange
        combine(store.stateFlow, snapshotFlow { splits.all }) { state, _ -> findPartner(state) }
            .distinctUntilChanged()
            .onEach(::show)
            .launchIn(scope)
    }

    private fun findPartner(state: BrowserState): Partner? {
        val selected = state.selectedTab ?: return null
        val split = splits.of(selected.id)?.takeIf { splits.isFree(it.partnerOf(selected.id)) } ?: return null
        val tab = state.findTab(split.partnerOf(selected.id)) ?: return null
        return Partner(
            tabId = tab.id,
            session = tab.engineState.engineSession,
            isCrashed = tab.engineState.crashed,
            url = tab.content.url,
            isSecure = tab.content.securityInfo.isSecureIfKnown(),
            split = split,
        )
    }

    private fun show(partner: Partner?) {
        this.partner = partner
        val wasSplit = panes.isSplit
        panes.showNextTo(
            partner?.let { Neighbour(it.session, isFirst = it.split.first == it.tabId, share = it.split.share) }
        )
        if (partner != null) {
            if (partner.session == null && !partner.isCrashed) {
                store.dispatch(EngineAction.CreateEngineSessionAction(partner.tabId))
            }
            if (!hasLayer) addLayer()
        }
        binding.splitLayer.isVisible = partner != null
        if (panes.isSplit != wasSplit) onChange()
    }

    private fun arrange(front: Rect, side: Rect?) {
        places = side?.let { front.toComposeIntRect() to it.toComposeIntRect() }
        binding.pageFrame.divide(if (side == null) emptyList() else listOf(front, side))
    }

    private fun addLayer() {
        hasLayer = true
        binding.splitLayer.setContent {
            FirefoxTheme {
                places?.let { (front, side) ->
                    val current = partner
                    SplitLayer(
                        front = front,
                        side = side,
                        onResize = { share -> partner?.let { splits.resize(it.tabId, share) } },
                        onTapPage = { panes.tap(it.x, it.y) },
                        onSwap = { partner?.let { splits.swap(it.tabId) } },
                        onEnd = { partner?.let { splits.end(it.tabId) } },
                        sideUrl = current?.url,
                        isSideSecure = current?.isSecure,
                    )
                }
            }
        }
    }
}
