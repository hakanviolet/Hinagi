// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.


import UIKit
import XCTest
@testable import Client

@MainActor
final class BottomBarTests: XCTestCase {
    func testTheSpaceBelowTheAddressBarStaysBelowIt() {
        let container = BaseAlphaStackView(frame: CGRect(x: 0, y: 0, width: 400, height: 94))
        container.addBottomInsetSpacer(spacerHeight: 0)
        let bar = UIView()
        container.addArrangedSubview(bar)
        container.addBottomInsetSpacer(spacerHeight: 34)
        container.layoutIfNeeded()

        XCTAssertEqual(bar.frame, CGRect(x: 0, y: 0, width: 400, height: 60))
    }
}
