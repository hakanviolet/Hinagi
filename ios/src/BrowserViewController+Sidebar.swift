// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import Common
import Redux
import UIKit

extension BrowserViewController {
    /// Goes to the empty page of the Space in front and lets an address be entered. It takes a new tab only if there is
    /// no empty one yet, so none are left behind when no address is entered after all.
    func startNewTab() {
        let isPrivate = tabManager.selectedTab?.isPrivate == true
        guard let blank = tabManager.blankTab(isPrivate: isPrivate) else { return topTabsDidPressNewTab(isPrivate) }
        if blank === tabManager.selectedTab { return selectLocationBarKeyCommand() }
        tabManager.selectTab(blank)
        focusLocationTextField(forTab: blank)
    }

    /// Puts the buttons next to the address where the settings want them now.
    func refreshToolbar() {
        addressToolbarContainer.newState(state: AddressToolbarContainerLens(appState: store.state, uuid: windowUUID))
    }

    /// The sidebar has an address bar of its own. The other one is only needed next to it to enter an address, and for
    /// what comes with it when a page is shown for reading.
    var isAddressBarNeeded: Bool {
        !sidebar.isDocked || addressToolbarContainer.inOverlayMode || readerModeBar != nil
    }

    /// Gives the page round corners, or both pages if there are two. When the address bar is small a page goes on below
    /// it, down to the edge.
    func shapePage() {
        let shape = contentContainer.mask as? PageShape ?? PageShape()
        shape.frame = contentContainer.bounds
        if contentContainer.mask !== shape { contentContainer.mask = shape }
        if let areas = splitView.areas(in: contentContainer.bounds) {
            shape.areas = areas
            return
        }
        var area = contentContainer.bounds
        let toolbar = store.state.componentState(ToolbarState.self, for: .toolbar, window: windowUUID)
        if toolbar?.isAddressBarMinimized == true, !sidebar.isDocked {
            area.size.height = view.bounds.maxY - contentContainer.frame.minY + PageShape.corner
        }
        shape.areas = [area]
    }
}
