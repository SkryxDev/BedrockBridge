import SwiftUI

/// Tells that a newer version is out.
struct UpdatePanel: View {
    let model: AppModel
    @Environment(\.openURL) private var openURL

    var body: some View {
        BottomPanel(visible: model.showsUpdate, onDismiss: model.postponeUpdate) {
            if let update = model.update {
                PanelPage(title: tr(.updateTitle(update.version)), detail: tr(.updateDetail(DeviceReport.version))) {
                    HStack(spacing: 10) {
                        SoftButton(text: tr(.updateLater), wide: true, action: model.postponeUpdate)
                        SoftButton(text: tr(.updateOpen), tint: Night.lantern, wide: true) {
                            model.updateOpen = false
                            if let page = URL(string: update.page) { openURL(page) }
                        }
                    }
                    .padding(.bottom, 6)
                }
            }
        }
    }
}
