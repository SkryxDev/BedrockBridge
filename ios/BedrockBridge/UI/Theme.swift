import SwiftUI

/// Il lato di un pixel della scena: anche angoli e bordi dei comandi stanno su questa griglia.
enum Pixel {
    static let size: CGFloat = 4
}

/// I colori del banner, visti di notte.
enum Night {
    static let sky = Color(hex: 0x121A2B)
    static let bedrock = Color(hex: 0x10151F)
    static let slot = Color(hex: 0x090D14)
    static let panel = Color(hex: 0x1B2433)
    static let panelLight = Color(hex: 0x2D3A4E)
    static let text = Color(hex: 0xEEF3F8)
    static let textSoft = Color(hex: 0xA7B4C5)
    static let hint = Color(hex: 0x7D8BA0)
    static let lantern = Color(hex: 0xFFB36B)
    static let lanternLight = Color(hex: 0xFFD9A8)
    static let lanternDark = Color(hex: 0xA9612B)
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

/// Un rettangolo a cui manca un pixel per angolo: l'unica curva permessa in un mondo a blocchi.
struct BlockShape: InsettableShape {
    var inset: CGFloat = 0

    func path(in bounds: CGRect) -> Path {
        let rect = bounds.insetBy(dx: inset, dy: inset)
        var path = Path()
        path.addRect(rect.insetBy(dx: Pixel.size, dy: 0))
        path.addRect(rect.insetBy(dx: 0, dy: Pixel.size))
        return path
    }

    func inset(by amount: CGFloat) -> BlockShape { BlockShape(inset: inset + amount) }
}
