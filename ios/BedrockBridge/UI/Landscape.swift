import SwiftUI

/// A server's background: the chosen photo, if there is one, otherwise its landscape.
struct Landscape: View {
    let scenery: Scenery
    let photo: String?
    /// An offline server loses color and light.
    var asleep = false
    var pixel = Pixel.size

    var body: some View {
        Night.slot
            .overlay {
                let landscape = SceneryPicture(scenery: scenery, pixel: pixel)
                if let photo { PhotoPicture(name: photo, otherwise: landscape) } else { landscape }
            }
            .clipped()
            .saturation(asleep ? 0.15 : 1)
            .colorMultiply(asleep ? Color(white: 0.6) : .white)
            .accessibilityHidden(true)
    }
}

private struct SceneryPicture: View {
    let scenery: Scenery
    let pixel: CGFloat
    @Environment(\.displayScale) private var scale

    var body: some View {
        GeometryReader { space in
            let unit = max(1, (pixel * scale).rounded()) / scale
            let columns = max(1, Int((space.size.width / unit).rounded(.up)))
            let rows = max(1, Int((space.size.height / unit).rounded(.up)))
            if let picture = Self.picture(scenery, columns, rows) {
                Image(decorative: picture, scale: 1)
                    .interpolation(.none)
                    .antialiased(false)
                    .resizable()
                    .frame(width: CGFloat(columns) * unit, height: CGFloat(rows) * unit)
                    // If half a pixel is left over, half stays out on each side; the ground stays whole.
                    .frame(width: space.size.width, height: space.size.height, alignment: .bottom)
            }
        }
    }

    @MainActor private static let drawn = NSCache<NSString, CGImage>()

    private static func picture(_ scenery: Scenery, _ columns: Int, _ rows: Int) -> CGImage? {
        let key = "\(scenery) \(columns) \(rows)" as NSString
        if let picture = drawn.object(forKey: key) { return picture }
        let pixels = renderScenery(scenery: scenery, width: UInt32(columns), height: UInt32(rows))
        guard let provider = CGDataProvider(data: pixels as CFData), let space = CGColorSpace(name: CGColorSpace.sRGB),
              let picture = CGImage(
                  width: columns, height: rows, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: columns * 4,
                  space: space, bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.noneSkipLast.rawValue), provider: provider,
                  decode: nil, shouldInterpolate: false, intent: .defaultIntent
              )
        else { return nil }
        drawn.setObject(picture, forKey: key)
        return picture
    }
}

private struct PhotoPicture: View {
    let name: String
    /// Shown if the photo's file is gone.
    let otherwise: SceneryPicture
    @State private var loaded: UIImage?
    @State private var missing = false

    var body: some View {
        // The color sets the size: the photo fills the space without widening it.
        Color.clear
            .overlay {
                if let photo = loaded ?? Photos.ready(name) {
                    Image(uiImage: photo).resizable().scaledToFill()
                } else if missing {
                    otherwise
                }
            }
            .task(id: name) {
                loaded = await Photos.load(name)
                missing = loaded == nil
            }
    }
}
