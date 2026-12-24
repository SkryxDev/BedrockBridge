import SwiftUI

/// Passes a server to a friend: a code to point the camera at, or a link to send.
struct SharePage: View {
    let server: SavedServer

    var body: some View {
        PanelPage(title: tr(.shareTitle(server.title)), detail: tr(.shareDetail)) {
            if let link = try? shareLink(address: server.address) {
                VStack(spacing: 18) {
                    QrCode(text: link).accessibilityLabel(tr(.shareCode(server.title)))
                    ShareLink(item: tr(.shareMessage(server.title, server.shownAddress, link))) { MainLabel(text: tr(.shareSend)) }
                        .buttonStyle(PressStyle())
                }
                .padding(.bottom, 6)
            }
        }
    }
}

private struct QrCode: View {
    let text: String
    @Environment(\.displayScale) private var scale

    private static let size: CGFloat = 248
    /// The same light color as the code.
    private static let paper = Color(red: 0xF2 / 255, green: 0xF5 / 255, blue: 0xFA / 255)

    var body: some View {
        if let code = qrPicture(text: text), let picture = CGImage.drawn(code.pixels, Int(code.side), Int(code.side)) {
            // Whole blocks only: a blurred edge makes the code harder to read.
            let side = CGFloat(code.side)
            let shown = (Self.size * scale / side).rounded(.down) * side / scale
            Image(uiImage: UIImage(cgImage: picture))
                .interpolation(.none)
                .antialiased(false)
                .resizable()
                .frame(width: shown, height: shown)
                .frame(width: Self.size, height: Self.size)
                .background(Self.paper)
                .clipShape(.rect(cornerRadius: 22))
        }
    }
}
