import SwiftUI

/// The framing, in scene pixels: how much sky, how much rock, how high the moon.
enum SceneFrame: Int {
    case panel, page
    /// Inside a card: the rock reaches the edge instead of fading into the background.
    case card

    // The page has more sky than on Android: here the clock and the camera reach further down.
    var sky: Int { [34, 47, 30][rawValue] }
    var rock: Int { [5, 8, 3][rawValue] }
    var moon: Int { [6, 17, 5][rawValue] }
}

/// The banner's scene, alive: the bridge builds itself as the steps succeed. On the right when the
/// server answers, on the left when the phone finds the console.
struct BridgeScene: View {
    let stage: Stage
    let frame: SceneFrame

    /// The moment that stays on screen without animations: the phone is calling.
    private static let stillTick = 15
    private static let beat = 0.07

    @Environment(\.displayScale) private var scale
    @Environment(\.animations) private var animations
    @Environment(\.console) private var console
    @State private var serverSide = Slide()
    @State private var consoleSide = Slide()
    @State private var opened = Date.now

    var body: some View {
        SceneSpace(rows: PixelScene.rows(frame), scale: scale) {
            GeometryReader { space in
                let unit = SceneSpace.unit(width: space.size.width, scale: scale)
                let scene = PixelScene.cached(
                    columns: max(Int((space.size.width / unit).rounded(.up)), PixelScene.minimumColumns), frame, console
                )
                TimelineView(.animation(minimumInterval: Self.beat, paused: !animations)) { time in
                    let now = time.date
                    let picture = scene.render(
                        stage: stage,
                        serverSide: animations ? serverSide.value(at: now) : serverSide.target,
                        consoleSide: animations ? consoleSide.value(at: now) : consoleSide.target,
                        tick: Self.stillTick + (animations ? max(Int(now.timeIntervalSince(opened) / Self.beat), 0) : 0)
                    )
                    if let picture {
                        Image(decorative: picture, scale: 1)
                            .interpolation(.none)
                            .antialiased(false)
                            .resizable()
                            .frame(width: CGFloat(scene.columns) * unit, height: CGFloat(scene.rows) * unit)
                            .frame(width: space.size.width)
                    }
                }
            }
        }
        .clipped()
        .accessibilityElement()
        .accessibilityLabel(tr(.sceneDescription))
        .onChange(of: stage, initial: true) { before, stage in
            // A scene that has just opened shows right away how far things are.
            let jump = before == stage
            serverSide.move(to: stage.serverReached ? 1 : 0, at: jump ? .distantPast : .now)
            consoleSide.move(to: stage.consoleReached ? 1 : 0, at: jump ? .distantPast : .now)
        }
    }
}

/// As wide as the space available and as tall as the scene's pixels need.
private struct SceneSpace: Layout {
    let rows: Int
    let scale: CGFloat

    /// A scene pixel covers a whole number of screen pixels, otherwise its edges would blur.
    static func unit(width: CGFloat, scale: CGFloat) -> CGFloat {
        let widest = (width * scale / CGFloat(PixelScene.minimumColumns)).rounded(.down)
        return max(1, min((Pixel.size * scale).rounded(), widest)) / scale
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? CGFloat(PixelScene.minimumColumns) * Pixel.size
        return CGSize(width: width, height: CGFloat(rows) * Self.unit(width: width, scale: scale))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        subviews.forEach { $0.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size)) }
    }
}

/// A value that slides to its target in little more than a second.
private struct Slide {
    private static let duration = 1.1
    private var origin: Float = 0
    private(set) var target: Float = 0
    private var since = Date.distantPast

    func value(at now: Date) -> Float {
        let share = Float(min(max(now.timeIntervalSince(since) / Self.duration, 0), 1))
        return origin + (target - origin) * share
    }

    mutating func move(to target: Float, at start: Date) {
        guard target != self.target else { return }
        origin = value(at: start)
        self.target = target
        since = start
    }
}

private enum Ink {
    static let sky: [UInt32] = [0x121A2B, 0x23405A, 0xE39A5B]
    static let star: UInt32 = 0xDBE7F3
    static let moon: UInt32 = 0xE9EEF3
    static let crater: UInt32 = 0xC3CDD8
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

/// All sizes are in scene pixels; `cx` is the phone's column, `deck` the bridge's floor.
@MainActor
final class PixelScene {
    nonisolated static let minimumColumns = 96
    private static let block = 5
    private static let planks = 4
    private static let pier = 5
    private static let bank = pier + planks * block
    private static let edge = 47
    private static let waterRows = 6
    private static let skyBands = 30
    private static let hop = [0, 0, 1, 2, 2, 1]
    private static let bayer = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]

    private struct Star { let x, y, phase: Int; let glow: Float }
    private struct Ripple { let x, y, width, phase: Int }

    let columns: Int
    let rows: Int
    private let frame: SceneFrame
    private let console: Console
    private let cx: Int
    private let deck: Int
    private let bedrock: Int
    private var random = SceneRandom(seed: 7)
    private var stars: [Star] = []
    private var ripples: [Ripple] = []
    private var backdrop: PixelBuffer

    private static var drawn: [PixelScene] = []

    static func rows(_ frame: SceneFrame) -> Int { frame.sky + 4 * block + frame.rock }

    /// The backdrop is only redrawn when the size changes.
    static func cached(columns: Int, _ frame: SceneFrame, _ console: Console) -> PixelScene {
        if let scene = drawn.first(where: { $0.columns == columns && $0.frame == frame && $0.console == console }) { return scene }
        let scene = PixelScene(columns: columns, frame, console)
        drawn = drawn.suffix(3) + [scene]
        return scene
    }

    private init(columns: Int, _ frame: SceneFrame, _ console: Console) {
        self.columns = columns
        self.frame = frame
        self.console = console
        cx = columns / 2
        deck = frame.sky
        bedrock = deck + 4 * Self.block
        rows = Self.rows(frame)
        backdrop = PixelBuffer(width: columns, height: rows)
        scatter()
        sky()
        moon()
        backdrop.rect(0, bedrock - Self.waterRows, columns, Self.waterRows, Ink.water)
        land()
        ground()
        for part in console.look.patches { draw(part, part.color, on: &backdrop) }
        server()
    }

    func render(stage: Stage, serverSide: Float, consoleSide: Float, tick: Int) -> CGImage? {
        var view = backdrop
        for star in stars {
            let twinkle = (tick / 4 + star.phase) % 32 < 2
            view.dot(star.x, star.y, Ink.star, opacity: twinkle ? star.glow * 0.25 : star.glow)
        }
        drawRipples(&view, tick)
        drawLights(&view, stage, tick)
        // The planks go from the phone to the server and from the console to the phone.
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

    // MARK: Backdrop

    private func scatter() {
        for _ in 0..<(columns / 2) {
            let star = Star(x: random.int(columns), y: random.int(deck - 14), phase: random.int(64), glow: 0.3 + 0.2 * Float(random.int(3)))
            let behindMoon = (frame.moon - 2...frame.moon + 9).contains(star.y) && (cx - 27...cx - 15).contains(star.x)
            let behindThings = star.y >= deck - 23 && ((cx - 8...cx + 8).contains(star.x) || star.x <= cx - Self.edge + 19 || star.y >= deck - 17)
            if !behindMoon && !behindThings { stars.append(star) }
        }
        for _ in 0..<8 {
            ripples.append(Ripple(x: random.int(18), y: bedrock - 1 - random.int(5), width: 3 + random.int(5), phase: random.int(40)))
        }
    }

    private func sky() {
        let horizon = bedrock - Self.waterRows
        for y in 0..<horizon {
            // Bands of color with dithering, as in old video games.
            let level = Float(y * Self.skyBands) / Float(horizon)
            for x in 0..<columns {
                let step = level - level.rounded(.down) > Float(Self.bayer[y % 4][x % 4]) / 16 ? Float(1) : 0
                let t = (level.rounded(.down) + step) / Float(Self.skyBands)
                let color = t < 0.62 ? mix(Ink.sky[0], Ink.sky[1], t / 0.62) : mix(Ink.sky[1], Ink.sky[2], min((t - 0.62) / 0.38, 1))
                backdrop.dot(x, y, color)
            }
        }
    }

    private func moon() {
        let x = cx - 24, y = frame.moon
        backdrop.rect(x - 1, y - 1, 9, 9, Ink.moon, opacity: 0.08)
        backdrop.rect(x, y, 7, 7, Ink.moon)
        backdrop.rect(x + 1, y + 1, 2, 2, Ink.crater)
        backdrop.rect(x + 4, y + 3, 2, 2, Ink.crater)
        backdrop.dot(x + 2, y + 5, Ink.crater)
    }

    private func place(_ x: Int, _ y: Int, grass: Bool = false) {
        let size = Self.block
        backdrop.rect(x, y, size, size, grass ? Ink.grass : random.pick(Ink.stone))
        backdrop.rect(x, y, size, 1, grass ? Ink.grassTop : Ink.stoneTop)
        if grass {
            backdrop.rect(x, y + 3, size, 2, Ink.stone[0])
            backdrop.dot(x + random.int(size), y + 3, Ink.grass)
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
        // The shoulders of the arch.
        place(cx - bank, deck + size)
        place(cx + bank - size, deck + size)
        backdrop.rect(cx - pier, deck, 2 * pier, 1, Ink.stone[2])
    }

    private func ground() {
        for y in 0..<frame.rock {
            var x = 0
            while x < columns {
                let run = 1 + random.int(3)
                let fades = frame != .card && random.share() < Float(y - 1) / Float(frame.rock - 2)
                backdrop.rect(x, bedrock + y, run, 1, fades ? Ink.floor : random.pick(Ink.bedrock))
                x += run
            }
        }
    }

    /// The console stands to the left of the bridge.
    private func draw(_ part: Patch, _ color: UInt32, on view: inout PixelBuffer) {
        view.rect(cx - Self.edge + Int(part.x), deck + Int(part.y), Int(part.width), Int(part.height), color)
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

    // MARK: What moves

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
        let light = stage.consoleReached ? Ink.green : stage == .waitingConsole && blink ? Ink.amber : Ink.crater
        draw(console.look.light, light, on: &view)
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

    /// A plank that drops into place when `progress` reaches its turn; before that its outline shows.
    private func drawPlank(_ view: inout PixelBuffer, x: Int, index: Int, progress: Float, next: Bool, turn: Int, tick: Int) {
        let size = Self.block
        let share = min(max(progress * Float(Self.planks) - Float(turn), 0), 1)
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
