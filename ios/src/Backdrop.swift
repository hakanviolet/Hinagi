// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at http://mozilla.org/MPL/2.0/.

import HinagiKit
import UIKit

/// The coloured paper of a Space, as large as the view.
final class Backdrop: UIView {
    private struct Look: Hashable {
        let field: ColorField
        let isDark: Bool
    }

    private struct Tile: Hashable {
        let texture: Texture
        let strength: Double
    }

    private let paper = UIImageView()
    private let texture = UIView()
    private var look: Look?
    /// Colours change much more often than textures do, which take longer to weave.
    private static var tiles: [Tile: UIImage] = [:]

    override init(frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
        isAccessibilityElement = false
        for view in [paper, texture] {
            view.frame = bounds
            view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            addSubview(view)
        }
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    func wear(_ field: ColorField, isDark: Bool) {
        let next = Look(field: field, isDark: isDark)
        guard next != look else { return }
        look = next
        paper.image = Self.paper(field, isDark: isDark)
        texture.backgroundColor = Self.texture(field).map { UIColor(patternImage: $0) }
    }

    /// A small picture is plenty, it is scaled up smoothly.
    private static func paper(_ field: ColorField, isDark: Bool) -> UIImage? {
        let (width, height) = (24, 48)
        let colors = field.render(width: width, height: height, tone: isDark ? .ink : .paper)
        return .of(colors, width: width, height: height)
    }

    private static func texture(_ field: ColorField) -> UIImage? {
        let key = Tile(texture: field.texture, strength: field.textureStrength)
        if let known = tiles[key] { return known }
        guard let tile = field.texture.tile(strength: field.textureStrength) else { return nil }
        let pixels = tile.map { ($0 > 0 ? HinagiKit.Color.white : .black).with(alpha: abs($0)) }
        let image = UIImage.of(pixels, width: Texture.tileSize, height: Texture.tileSize, scale: 2)
        // While its strength is being changed there is a new one for every step.
        if tiles.count > 12 { tiles = [:] }
        tiles[key] = image
        return image
    }
}

/// The colours of the Space in view, and above them those of the next one while a finger pulls it closer.
final class Ground: UIView {
    private let near = Backdrop()
    private let approaching = Backdrop()

    override init(frame: CGRect) {
        super.init(frame: frame)
        isUserInteractionEnabled = false
        fill(with: near)
        fill(with: approaching)
        approaching.alpha = 0
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    /// - Parameter share: How much there is to see of `other`, from 0 to 1.
    func wear(_ field: ColorField, and other: ColorField? = nil, share: CGFloat = 0, isDark: Bool) {
        near.wear(field, isDark: isDark)
        if let other { approaching.wear(other, isDark: isDark) }
        approaching.alpha = other == nil ? 0 : share
    }
}

extension UIImage {
    /// A picture made of single pixels, row by row.
    static func of(_ colors: [HinagiKit.Color], width: Int, height: Int, scale: CGFloat = 1) -> UIImage? {
        // The channels are stored as they look once the transparency is applied.
        let bytes = colors.flatMap { color in
            [color.red * color.alpha, color.green * color.alpha, color.blue * color.alpha, color.alpha]
                .map { UInt8(($0 * 255).rounded()) }
        }
        guard let provider = CGDataProvider(data: Data(bytes) as CFData),
              let space = CGColorSpace(name: CGColorSpace.sRGB),
              let image = CGImage(
                width: width,
                height: height,
                bitsPerComponent: 8,
                bitsPerPixel: 32,
                bytesPerRow: width * 4,
                space: space,
                bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue),
                provider: provider,
                decode: nil,
                shouldInterpolate: true,
                intent: .defaultIntent
              )
        else { return nil }
        return UIImage(cgImage: image, scale: scale, orientation: .up)
    }
}
