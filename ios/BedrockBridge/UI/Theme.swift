import SwiftUI

/// The side of a pixel in the scenes and landscapes.
enum Pixel {
    static let size: CGFloat = 3.5
}

/// The banner's colors, seen at night.
enum Night {
    static let bedrock = Color(hex: 0x10151F)
    static let slot = Color(hex: 0x090D14)
    static let panel = Color(hex: 0x1B2433)
    static let tile = Color(hex: 0x253147)
    static let button = Color(hex: 0x2B384D)
    static let line = Color(hex: 0x33415A)
    static let divider = Color(hex: 0x2A3548)
    static let shade = Color(hex: 0x070B12)
    static let scrim = Color(hex: 0x05080E)
    static let text = Color(hex: 0xEEF3F8)
    static let textOnPicture = Color(hex: 0xD3DCE7)
    static let textSoft = Color(hex: 0xA7B4C5)
    static let hint = Color(hex: 0x8794A8)
    static let lantern = Color(hex: 0xFFB36B)
    static let lanternLight = Color(hex: 0xFFD9A8)
    static let onLantern = Color(hex: 0x2E1804)
    static let grass = Color(hex: 0x7ED3B1)
    static let alarm = Color(hex: 0xFF9C8F)
}

extension Color {
    init(hex: UInt32) {
        self.init(
            .sRGB,
            red: Double(hex >> 16 & 0xFF) / 255, green: Double(hex >> 8 & 0xFF) / 255, blue: Double(hex & 0xFF) / 255
        )
    }
}

/// The text sizes, the same as the Android app's. The font is wide: letters sit a little closer.
struct Type {
    enum Weight: String { case regular = "Regular", semibold = "SemiBold", bold = "Bold", extrabold = "ExtraBold" }

    let size: CGFloat
    let line: CGFloat
    var weight = Weight.regular
    var spacing: CGFloat = -0.02
    var like = Font.TextStyle.body

    static let headlineLarge = Type(size: 32, line: 40, weight: .extrabold, spacing: -0.04, like: .largeTitle)
    static let headlineMedium = Type(size: 26, line: 34, weight: .bold, spacing: -0.04, like: .title)
    static let titleLarge = Type(size: 19, line: 26, weight: .bold, spacing: -0.03, like: .title3)
    static let titleMedium = Type(size: 17.5, line: 25, weight: .bold, spacing: -0.04, like: .headline)
    static let titleSmall = Type(size: 15, line: 21, weight: .semibold, like: .headline)
    static let bodyLarge = Type(size: 14.5, line: 22)
    static let bodyMedium = Type(size: 14, line: 21)
    static let bodySmall = Type(size: 12.5, line: 18, like: .subheadline)
    static let labelLarge = Type(size: 17, line: 24, weight: .bold, like: .headline)
    static let labelMedium = Type(size: 14.5, line: 20, weight: .bold, like: .headline)
    static let labelSmall = Type(size: 12, line: 17, weight: .semibold, like: .footnote)
    static let step = Type(size: 11.3, line: 17, weight: .semibold, like: .footnote)
    static let log = Type(size: 11, line: 18, like: .footnote)
}

private struct TypeModifier: ViewModifier {
    /// How tall a line of JetBrains Mono is compared with the text size.
    private static let naturalLine: CGFloat = 1.32

    let type: Type
    @ScaledMetric private var scale: CGFloat

    init(type: Type) {
        self.type = type
        _scale = ScaledMetric(wrappedValue: 1, relativeTo: type.like)
    }

    func body(content: Content) -> some View {
        content
            .font(.custom("JetBrainsMono-\(type.weight.rawValue)", fixedSize: type.size * scale))
            .tracking(type.size * type.spacing * scale)
            .lineSpacing(max(0, type.line - type.size * Self.naturalLine) * scale)
    }
}

extension View {
    func type(_ type: Type, _ color: Color = Night.text) -> some View {
        modifier(TypeModifier(type: type)).foregroundStyle(color)
    }
}

extension EnvironmentValues {
    /// False when the user has turned animations off, here or in the phone's settings.
    @Entry var animations = true
}
