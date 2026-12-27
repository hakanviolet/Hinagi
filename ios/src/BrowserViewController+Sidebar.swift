// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.


import Common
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

    /// Gives the page round corners. When the address bar is small the page goes on below it, down to the edge.
    func shapePage(isBarMinimized: Bool) {
        let radius: CGFloat = 16
        var frame = contentContainer.bounds
        if isBarMinimized { frame.size.height = view.bounds.maxY - contentContainer.frame.minY + radius }
        if let shape = contentContainer.mask {
            if shape.frame != frame { shape.frame = frame }
            return
        }
        let shape = UIView(frame: frame)
        shape.backgroundColor = .black
        shape.layer.cornerRadius = radius
        shape.layer.cornerCurve = .continuous
        contentContainer.mask = shape
    }
}
