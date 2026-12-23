import CoreGraphics
import Foundation

/// Una tela in cui un'unità è un pixel del disegno, da ingrandire senza sfumature. I colori sono 0xRRGGBB.
struct PixelBuffer {
    let width: Int
    let height: Int
    private var pixels: [UInt32]

    init(width: Int, height: Int) {
        self.width = width
        self.height = height
        pixels = Array(repeating: 0, count: width * height)
    }

    /// Con `opacity` sotto 1 il colore si mescola a ciò che c'è già.
    mutating func rect(_ x: Int, _ y: Int, _ w: Int, _ h: Int, _ color: UInt32, opacity: Double = 1) {
        let columns = max(x, 0)..<max(min(x + w, width), max(x, 0))
        for row in max(y, 0)..<max(min(y + h, height), max(y, 0)) {
            for column in columns {
                let index = row * width + column
                pixels[index] = opacity >= 1 ? color : mix(pixels[index], color, opacity)
            }
        }
    }

    mutating func dot(_ x: Int, _ y: Int, _ color: UInt32, opacity: Double = 1) {
        rect(x, y, 1, 1, color, opacity: opacity)
    }

    /// Disegna un motivo a righe di testo: ogni `#` è un pixel.
    mutating func glyph(_ x: Int, _ y: Int, _ rows: [String], _ color: UInt32) {
        for (row, line) in rows.enumerated() {
            for (column, mark) in line.enumerated() where mark == "#" { dot(x + column, y + row, color) }
        }
    }

    func image() -> CGImage? {
        let data = pixels.withUnsafeBytes { Data($0) }
        guard let provider = CGDataProvider(data: data as CFData), let space = CGColorSpace(name: CGColorSpace.sRGB)
        else { return nil }
        let layout = CGBitmapInfo.byteOrder32Little.rawValue | CGImageAlphaInfo.noneSkipFirst.rawValue
        return CGImage(
            width: width, height: height, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: width * 4,
            space: space, bitmapInfo: CGBitmapInfo(rawValue: layout), provider: provider,
            decode: nil, shouldInterpolate: false, intent: .defaultIntent
        )
    }
}

func mix(_ from: UInt32, _ to: UInt32, _ amount: Double) -> UInt32 {
    func channel(_ shift: UInt32) -> UInt32 {
        let a = Double(from >> shift & 0xFF)
        let b = Double(to >> shift & 0xFF)
        return UInt32(a + (b - a) * amount) << shift
    }
    return channel(16) | channel(8) | channel(0)
}

/// Sempre gli stessi numeri: stelle e pietre non devono cambiare posto a ogni apertura.
struct FixedRandom: RandomNumberGenerator {
    private var state: UInt64

    init(seed: UInt64) { state = seed }

    mutating func next() -> UInt64 {
        state &+= 0x9E37_79B9_7F4A_7C15
        var z = state
        z = (z ^ (z >> 30)) &* 0xBF58_476D_1CE4_E5B9
        z = (z ^ (z >> 27)) &* 0x94D0_49BB_1331_11EB
        return z ^ (z >> 31)
    }
}

/// Le lettere di «BedrockBridge», le stesse del banner.
enum Glyphs {
    static let letters: [Character: [String]] = [
        "B": ["####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."],
        "E": ["#####", "#....", "#....", "####.", "#....", "#....", "#####"],
        "D": ["####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."],
        "R": ["####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"],
        "O": [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
        "C": [".####", "#....", "#....", "#....", "#....", "#....", ".####"],
        "K": ["#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"],
        "I": ["#####", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"],
        "G": [".####", "#....", "#....", "#.###", "#...#", "#...#", ".####"],
    ]

    static let check = ["......#", ".....##", "#...##.", "##.##..", ".###...", "..#...."]
}
