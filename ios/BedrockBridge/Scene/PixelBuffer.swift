import CoreGraphics
import Foundation

/// A canvas where one unit is one pixel of the drawing, to be enlarged without smoothing. Colors are 0xRRGGBB.
struct PixelBuffer {
    let width: Int
    let height: Int
    private var pixels: [UInt32]

    init(width: Int, height: Int) {
        self.width = width
        self.height = height
        pixels = Array(repeating: 0, count: width * height)
    }

    /// With `opacity` below 1 the color blends with what is already there.
    mutating func rect(_ x: Int, _ y: Int, _ w: Int, _ h: Int, _ color: UInt32, opacity: Float = 1) {
        let columns = max(x, 0)..<max(min(x + w, width), max(x, 0))
        for row in max(y, 0)..<max(min(y + h, height), max(y, 0)) {
            for column in columns {
                let index = row * width + column
                pixels[index] = opacity >= 1 ? color : mix(pixels[index], color, opacity)
            }
        }
    }

    mutating func dot(_ x: Int, _ y: Int, _ color: UInt32, opacity: Float = 1) {
        rect(x, y, 1, 1, color, opacity: opacity)
    }

    /// Draws a pattern made of text rows: every `#` is a pixel.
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

func mix(_ from: UInt32, _ to: UInt32, _ amount: Float) -> UInt32 {
    func channel(_ shift: UInt32) -> UInt32 {
        let a = Float(from >> shift & 0xFF)
        let b = Float(to >> shift & 0xFF)
        return UInt32(a + (b - a) * amount) << shift
    }
    return channel(16) | channel(8) | channel(0)
}

/// Kotlin's generator: stars and stones fall in the same places as in the Android app.
struct SceneRandom {
    private var x: Int32, y: Int32, z: Int32 = 0, w: Int32 = 0, v: Int32, addend: Int32

    init(seed: Int32) {
        x = seed
        y = seed >> 31
        v = ~seed
        addend = (seed << 10) ^ Int32(bitPattern: UInt32(bitPattern: seed >> 31) >> 4)
        for _ in 0..<64 { _ = next() }
    }

    private mutating func next() -> UInt32 {
        var t = x ^ Int32(bitPattern: UInt32(bitPattern: x) >> 2)
        x = y
        y = z
        z = w
        w = v
        t = (t ^ (t << 1)) ^ v ^ (v << 4)
        v = t
        addend &+= 362_437
        return UInt32(bitPattern: t &+ addend)
    }

    mutating func int(_ limit: Int) -> Int {
        let limit = Int32(limit)
        if limit & -limit == limit {
            let bits = 31 - limit.leadingZeroBitCount
            return bits == 0 ? { _ = next(); return 0 }() : Int(next() >> UInt32(32 - bits))
        }
        while true {
            let bits = Int32(next() >> 1), value = bits % limit
            if bits &- value &+ (limit - 1) >= 0 { return Int(value) }
        }
    }

    mutating func share() -> Float { Float(next() >> 8) / Float(1 << 24) }

    mutating func pick(_ colors: [UInt32]) -> UInt32 { colors[int(colors.count)] }
}

/// Patterns made of text rows: every `#` is a pixel.
enum Glyphs {
    /// The letters of “BedrockBridge”, the same as the banner's.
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

    static let server = ["#########", "#......##", "#########", ".........", "#########", "#......##", "#########"]
    static let console = ["###########", "#.........#", "#.####..#.#", "#.........#", "###########"]
    static let pad = ["..#.....#..", ".#########.", "###.###.###", "##...##.###", "###.###.###", "####...####", "##.......##"]
    static let check = ["......#", ".....##", "#...##.", "##.##..", ".###...", "..#...."]
}
