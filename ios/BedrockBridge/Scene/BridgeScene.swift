import SwiftUI

/// La scena del banner, viva: il ponte si costruisce man mano che i passi riescono. A destra quando
/// il server risponde, a sinistra quando il telefono trova la console.
struct BridgeScene: View {
    let stage: Stage
    let width: CGFloat
    /// Lo spazio occupato dall'orologio, che il cielo copre.
    let inset: CGFloat

    @Environment(\.displayScale) private var scale
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var serverSide = Slide()
    @State private var consoleSide = Slide()

    var body: some View {
        // Un pixel della scena copre un numero intero di pixel dello schermo, altrimenti i bordi sfumano.
        let device = max(1, min((Pixel.size * scale).rounded(), (width * scale / CGFloat(PixelScene.minimumColumns)).rounded(.down)))
        let unit = device / scale
        let scene = PixelScene.cached(columns: Int((width / unit).rounded(.up)), skyInset: Int((inset / unit).rounded(.up)))
        TimelineView(.animation(minimumInterval: 0.07, paused: reduceMotion)) { context in
            let now = context.date
            let frame = scene.render(
                stage: stage,
                serverSide: reduceMotion ? serverSide.target : serverSide.value(at: now),
                consoleSide: reduceMotion ? consoleSide.target : consoleSide.value(at: now),
                tick: reduceMotion ? 0 : Int(now.timeIntervalSinceReferenceDate / 0.07) % 100_000
            )
            if let frame {
                Image(decorative: frame, scale: 1)
                    .interpolation(.none)
                    .antialiased(false)
                    .resizable()
                    .frame(width: CGFloat(scene.columns) * unit, height: CGFloat(scene.rows) * unit)
            }
        }
        .frame(width: width, height: CGFloat(scene.rows) * unit)
        .clipped()
        .accessibilityElement()
        .accessibilityLabel("Un ponte di blocchi tra la console, il telefono e il server")
        .onChange(of: stage, initial: true) { _, stage in
            serverSide.move(to: stage.serverReached ? 1 : 0)
            consoleSide.move(to: stage.consoleReached ? 1 : 0)
        }
    }
}

/// Un valore che scorre verso la sua meta in poco più di un secondo.
private struct Slide {
    private static let duration = 1.1
    private var origin = 0.0
    private(set) var target = 0.0
    private var since = Date.distantPast

    func value(at now: Date) -> Double {
        let share = min(max(now.timeIntervalSince(since) / Self.duration, 0), 1)
        return origin + (target - origin) * share
    }

    mutating func move(to target: Double) {
        guard target != self.target else { return }
        let now = Date.now
        origin = value(at: now)
        self.target = target
        since = now
    }
}

private enum Ink {
    static let sky: [UInt32] = [0x121A2B, 0x23405A, 0xE39A5B]
    static let star: UInt32 = 0xDBE7F3
    static let moon: UInt32 = 0xE9EEF3
    static let crater: UInt32 = 0xC3CDD8
    static let titleLight: UInt32 = 0xF4F7FA
    static let titleLightSide: UInt32 = 0x8093AB
    static let titleWarm: UInt32 = 0xFFB36B
    static let titleWarmSide: UInt32 = 0xA9612B
    static let stone: [UInt32] = [0x39465A, 0x334053, 0x3F4D62, 0x2E3A4C]
    static let stoneTop: UInt32 = 0x4C5B72
    static let grass: UInt32 = 0x4FAE8B
    static let grassTop: UInt32 = 0x7ED3B1
    static let water: UInt32 = 0x1B3550
    static let ripple: UInt32 = 0x3D6B8F
    static let plank: [UInt32] = [0x8A5A3C, 0x7D5136, 0x94633F]
    static let plankTop: UInt32 = 0xB98154
    static let rail: UInt32 = 0x94633F
    static let post: UInt32 = 0x6B4530
    static let bedrock: [UInt32] = [0x2A3240, 0x1C2330, 0x3A4454, 0x141A25]
    static let floor: UInt32 = 0x10151F
    static let green: UInt32 = 0x4FD39B
    static let amber: UInt32 = 0xFFB36B
    static let red: UInt32 = 0xFF6B5E
    static let ledOff: UInt32 = 0x4A586B
    static let packet: UInt32 = 0xFFD9A8
    static let packetCore: UInt32 = 0xFFF6E8
}

/// Tutte le misure sono in pixel della scena; `cx` è la colonna del telefono, `deck` il piano del ponte.
@MainActor
final class PixelScene {
    static let minimumColumns = 96
    private static let block = 5
    private static let planks = 4
    private static let pier = 5
    private static let bank = pier + planks * block
    private static let edge = 47
    private static let waterRows = 6
    private static let skyBands = 30
    private static let hop = [0, 0, 1, 2, 2, 1]
    private static let bayer = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]

    private struct Star { let x, y, phase: Int; let glow: Double }
    private struct Ripple { let x, y, width, phase: Int }

    let columns: Int
    let rows: Int
    private let skyInset: Int
    private let cx: Int
    private let title: Int
    private let deck: Int
    private let bedrock: Int
    private var random = FixedRandom(seed: 11)
    private var stars: [Star] = []
    private var ripples: [Ripple] = []
    private var backdrop: PixelBuffer

    private static var last: PixelScene?

    /// Il fondale si ridisegna solo quando cambiano le misure.
    static func cached(columns: Int, skyInset: Int) -> PixelScene {
        if let last, last.columns == columns, last.skyInset == skyInset { return last }
        let scene = PixelScene(columns: columns, skyInset: skyInset)
        last = scene
        return scene
    }

    private init(columns: Int, skyInset: Int) {
        self.columns = columns
        self.skyInset = skyInset
        cx = columns / 2
        title = skyInset + 5
        deck = title + 40
        bedrock = deck + 4 * Self.block
        rows = bedrock + 2 * Self.block
        backdrop = PixelBuffer(width: columns, height: rows)
        scatter()
        sky()
        moon()
        wordmark()
        backdrop.rect(0, bedrock - Self.waterRows, columns, Self.waterRows, Ink.water)
        land()
        ground()
        console()
        server()
    }

    func render(stage: Stage, serverSide: Double, consoleSide: Double, tick: Int) -> CGImage? {
        var view = backdrop
        for star in stars {
            let twinkle = (tick / 4 + star.phase) % 32 < 2
            view.dot(star.x, star.y, Ink.star, opacity: twinkle ? star.glow * 0.25 : star.glow)
        }
        drawRipples(&view, tick)
        drawLights(&view, stage, tick)
        // Le assi partono dal telefono verso il server e dalla console verso il telefono.
        for index in 0..<Self.planks {
            drawPlank(&view, x: cx + Self.pier + index * Self.block, index: index, progress: serverSide,
                      next: stage == .contacting, turn: index, tick: tick)
            drawPlank(&view, x: cx - Self.pier - (index + 1) * Self.block, index: index, progress: consoleSide,
                      next: stage == .waitingConsole, turn: Self.planks - 1 - index, tick: tick)
        }
        drawTraffic(&view, stage, tick)
        drawPhone(&view, stage, tick)
        return view.image()
    }

    // MARK: Fondale

    private func scatter() {
        for _ in 0..<(columns / 2) {
            let star = Star(
                x: Int.random(in: 0..<columns, using: &random), y: Int.random(in: 0..<(deck - 14), using: &random),
                phase: Int.random(in: 0..<64, using: &random), glow: 0.3 + 0.2 * Double(Int.random(in: 0..<3, using: &random))
            )
            let behindTitle = (title - 2...title + 9).contains(star.y) && (cx - 42...cx + 42).contains(star.x)
            let behindMoon = (title + 11...title + 22).contains(star.y) && (cx - 27...cx - 15).contains(star.x)
            let behindThings = star.y >= deck - 23 && ((cx - 8...cx + 8).contains(star.x) || star.y >= deck - 17)
            if !behindTitle && !behindMoon && !behindThings { stars.append(star) }
        }
        for _ in 0..<8 {
            ripples.append(Ripple(
                x: Int.random(in: 0..<18, using: &random), y: bedrock - 1 - Int.random(in: 0..<5, using: &random),
                width: Int.random(in: 3..<8, using: &random), phase: Int.random(in: 0..<40, using: &random)
            ))
        }
    }

    private func sky() {
        let horizon = bedrock - Self.waterRows
        for y in 0..<horizon {
            // Fasce di colore con retino, come nei vecchi videogiochi.
            let level = Double(y * Self.skyBands) / Double(horizon)
            for x in 0..<columns {
                let step = level - level.rounded(.down) > Double(Self.bayer[y % 4][x % 4]) / 16 ? 1.0 : 0
                let t = (level.rounded(.down) + step) / Double(Self.skyBands)
                let color = t < 0.62 ? mix(Ink.sky[0], Ink.sky[1], t / 0.62) : mix(Ink.sky[1], Ink.sky[2], min((t - 0.62) / 0.38, 1))
                backdrop.dot(x, y, color)
            }
        }
    }

    private func moon() {
        let x = cx - 24, y = title + 13
        backdrop.rect(x - 1, y - 1, 9, 9, Ink.moon, opacity: 0.08)
        backdrop.rect(x, y, 7, 7, Ink.moon)
        backdrop.rect(x + 1, y + 1, 2, 2, Ink.crater)
        backdrop.rect(x + 4, y + 3, 2, 2, Ink.crater)
        backdrop.dot(x + 2, y + 5, Ink.crater)
    }

    private func wordmark() {
        let text = Array("BEDROCKBRIDGE")
        let start = cx - (text.count * 6 - 1) / 2
        for (index, letter) in text.enumerated() {
            guard let rows = Glyphs.letters[letter] else { continue }
            let warm = index >= 7
            // Ogni lettera ha uno spessore sotto, come i pulsanti.
            backdrop.glyph(start + index * 6, title + 1, rows, warm ? Ink.titleWarmSide : Ink.titleLightSide)
            backdrop.glyph(start + index * 6, title, rows, warm ? Ink.titleWarm : Ink.titleLight)
        }
    }

    private func place(_ x: Int, _ y: Int, grass: Bool = false) {
        let size = Self.block
        backdrop.rect(x, y, size, size, grass ? Ink.grass : Ink.stone.randomElement(using: &random)!)
        backdrop.rect(x, y, size, 1, grass ? Ink.grassTop : Ink.stoneTop)
        if grass {
            backdrop.rect(x, y + 3, size, 2, Ink.stone[0])
            backdrop.dot(x + Int.random(in: 0..<size, using: &random), y + 3, Ink.grass)
        }
    }

    private func land() {
        let size = Self.block, bank = Self.bank, pier = Self.pier
        for level in 0..<4 {
            let y = deck + level * size
            for x in stride(from: cx - bank - size, through: -size, by: -size) { place(x, y, grass: level == 0) }
            for x in stride(from: cx + bank, through: columns, by: size) { place(x, y, grass: level == 0) }
            place(cx - pier, y)
            place(cx - pier + size, y)
        }
        // Le spalle dell'arco.
        place(cx - bank, deck + size)
        place(cx + bank - size, deck + size)
        backdrop.rect(cx - pier, deck, 2 * pier, 1, Ink.stone[2])
    }

    private func ground() {
        for y in 0..<(2 * Self.block) {
            var x = 0
            while x < columns {
                let run = Int.random(in: 1...3, using: &random)
                let fades = Double.random(in: 0..<1, using: &random) < Double(y - 2) / Double(2 * Self.block - 3)
                backdrop.rect(x, bedrock + y, run, 1, fades ? Ink.floor : Ink.bedrock.randomElement(using: &random)!)
                x += run
            }
        }
    }

    private func console() {
        let x = cx - Self.edge
        backdrop.rect(x, deck - 12, 19, 12, 0xE9EEF3)
        backdrop.rect(x, deck - 12, 19, 1, 0xFFFFFF)
        backdrop.rect(x, deck - 2, 19, 2, 0xC3CDD8)
        backdrop.rect(x + 3, deck - 9, 9, 1, 0x8896A6)
    }

    private func server() {
        let x = cx + Self.edge - 19
        for unit in 1...3 {
            let y = deck - 5 * unit
            backdrop.rect(x, y, 19, 5, 0x1A2433)
            backdrop.rect(x, y, 19, 1, 0x3A4C66)
            backdrop.rect(x + 2, y + 2, 8, 1, 0x5F7288)
        }
    }

    // MARK: Ciò che si muove

    private func drawRipples(_ view: inout PixelBuffer, _ tick: Int) {
        let span = Self.bank - Self.pier
        for (index, ripple) in ripples.enumerated() {
            let sway = (tick / 9 + ripple.phase) % 4 < 2 ? 0 : 1
            let channel = index.isMultiple(of: 2) ? cx - Self.bank : cx + Self.pier
            let from = channel + (ripple.x + sway) % span
            view.rect(from, ripple.y, min(ripple.width, channel + span - from), 1, Ink.ripple, opacity: 0.7)
        }
    }

    private func drawLights(_ view: inout PixelBuffer, _ stage: Stage, _ tick: Int) {
        let blink = (tick / 6).isMultiple(of: 2)
        let console = stage.consoleReached ? Ink.green : stage == .waitingConsole && blink ? Ink.amber : Ink.crater
        view.rect(cx - Self.edge + 14, deck - 9, 2, 2, console)
        for unit in 0..<3 {
            let y = deck - 5 * (unit + 1) + 2
            let status = stage.serverReached ? Ink.green
                : stage == .serverDown ? Ink.red
                : stage == .contacting && tick / 4 % 3 == unit ? Ink.amber : Ink.ledOff
            let busy = stage.serverReached && (tick / 3 + unit * 5) % 7 < 4
            view.rect(cx + Self.edge - 7, y, 2, 2, status)
            view.rect(cx + Self.edge - 4, y, 2, 2, busy ? Ink.amber : Ink.ledOff)
        }
    }

    /// Un'asse che cade al suo posto quando `progress` raggiunge il suo turno; prima se ne vede la traccia.
    private func drawPlank(_ view: inout PixelBuffer, x: Int, index: Int, progress: Double, next: Bool, turn: Int, tick: Int) {
        let size = Self.block
        let share = min(max(progress * Double(Self.planks) - Double(turn), 0), 1)
        if share <= 0 {
            let wave = Self.planks + 2
            let lit = next && ((tick / 3 - turn) % wave + wave) % wave == 0
            for dx in stride(from: 0, to: size, by: 2) {
                view.dot(x + dx, deck, Ink.packet, opacity: lit ? 0.75 : 0.3)
                view.dot(x + dx, deck + 3, Ink.packet, opacity: lit ? 0.75 : 0.3)
            }
            return
        }
        let y = deck - Int((1 - share * share) * 14)
        view.rect(x, y, size, 4, Ink.plank[index % Ink.plank.count])
        view.rect(x, y, size, 1, Ink.plankTop)
        view.dot(x + 1 + index % 3, y + 2, Ink.post)
        view.rect(x + 2, y - 4, 1, 4, Ink.post)
        view.rect(x, y - 5, size, 1, Ink.rail)
    }

    private func drawTraffic(_ view: inout PixelBuffer, _ stage: Stage, _ tick: Int) {
        let length: Int, count: Int
        switch stage {
        case .joining: (length, count) = (24, 1)
        case .transferred: (length, count) = (52, 3)
        default: return
        }
        for index in 0..<count {
            let x = cx - 27 + (tick + index * length / count) % length
            let y = deck - 3 - Self.hop[(tick + index) % Self.hop.count]
            view.rect(x, y, 3, 3, Ink.packet)
            view.dot(x + 1, y + 1, Ink.packetCore)
        }
    }

    private func drawPhone(_ view: inout PixelBuffer, _ stage: Stage, _ tick: Int) {
        let on = stage != .idle
        let top = deck - 21
        view.rect(cx - 6, top, 13, 21, 0x3A4C66)
        view.rect(cx - 6, top + 1, 13, 20, 0x0A0F18)
        view.rect(cx - 5, top + 2, 11, 15, on ? 0x2A6F8F : 0x182636)
        view.rect(cx - 1, deck - 3, 3, 1, 0x5F7288)
        if stage == .transferred {
            view.glyph(cx - 3, top + 6, Glyphs.check, Ink.grassTop)
            return
        }
        let calling = stage == .waitingConsole
        let lit = calling ? tick / 5 % 4 : 3
        for bar in 0..<3 {
            let height = 3 + bar * 3
            view.rect(cx - 4 + bar * 3, top + 13 - height, 2, height, !on ? 0x2B3D52 : bar < lit ? Ink.amber : 0x4B86A2)
        }
        view.rect(cx - 4, top + 14, 8, 1, on ? Ink.star : 0x2B3D52)
        guard calling else { return }
        for wave in 0..<lit {
            let half = 2 + wave * 2, x = cx - 9 - wave * 3
            view.rect(x, deck - 13 - half, 1, half * 2 + 1, Ink.amber)
            view.dot(x + 1, deck - 14 - half, Ink.amber)
            view.dot(x + 1, deck - 12 + half, Ink.amber)
        }
    }
}
