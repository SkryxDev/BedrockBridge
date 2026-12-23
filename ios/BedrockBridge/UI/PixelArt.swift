import SwiftUI

/// A pixel pattern as an icon.
struct PixelIcon: View {
    let rows: [String]
    let color: Color
    var pixel: CGFloat = 2

    var body: some View {
        Motif(rows: rows).fill(color)
            .frame(width: pixel * CGFloat(rows[0].count), height: pixel * CGFloat(rows.count))
            .accessibilityHidden(true)
    }
}

/// The app's name as on the banner: every letter has some thickness below.
struct Wordmark: View {
    var pixel: CGFloat = 3
    private static let letters = "BEDROCKBRIDGE".compactMap { Glyphs.letters[$0] }

    var body: some View {
        HStack(alignment: .top, spacing: pixel) {
            ForEach(Self.letters.indices, id: \.self) { index in
                let warm = index >= 7
                ZStack(alignment: .top) {
                    PixelIcon(rows: Self.letters[index], color: Color(hex: warm ? 0xA9612B : 0x8093AB), pixel: pixel).padding(.top, pixel)
                    PixelIcon(rows: Self.letters[index], color: warm ? Night.lantern : Color(hex: 0xF4F7FA), pixel: pixel)
                }
            }
        }
        .accessibilityElement()
        .accessibilityLabel("BedrockBridge")
    }
}

private struct Motif: Shape {
    let rows: [String]

    func path(in rect: CGRect) -> Path {
        let dot = rect.height / CGFloat(rows.count)
        var path = Path()
        for (row, line) in rows.enumerated() {
            // One stroke for every run of adjacent pixels, so that no gaps are left.
            var start: Int?
            for (column, mark) in (line + ".").enumerated() {
                if mark == "#" {
                    start = start ?? column
                } else if let from = start {
                    path.addRect(CGRect(x: CGFloat(from) * dot, y: CGFloat(row) * dot, width: CGFloat(column - from) * dot, height: dot))
                    start = nil
                }
            }
        }
        return path
    }
}
