import SwiftUI

extension EnvironmentValues {
    /// The console that texts and drawings refer to.
    @Entry var console = Console.xbox
}

extension Console {
    private static let looks = Dictionary(uniqueKeysWithValues: allConsoles().map { ($0, consoleLook(console: $0)) })
    var look: ConsoleLook { Self.looks[self]! }
}

/// Asks what the user plays on. The first time nothing is chosen yet and there is nowhere to go back to.
struct ConsolePage: View {
    let model: AppModel

    /// The page must not change its look while it is leaving.
    @State private var chosen: Console?

    init(model: AppModel) {
        self.model = model
        _chosen = State(initialValue: model.settings.console)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                if chosen == nil {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(.consoleQuestion).type(.headlineMedium).accessibilityAddTraits(.isHeader)
                        Text(.consoleQuestionDetail).type(.bodyMedium, Night.textSoft)
                    }
                    .padding(.horizontal, 4).padding(.top, 8)
                } else {
                    PageTitle(title: tr(.consoleTitle)).padding(.bottom, -12)
                }
                ForEach(allConsoles(), id: \.self, content: card)
                Text(.consoleAll).type(.bodyMedium, Night.textSoft)
                    .padding(.horizontal, 4).padding(.top, 4)
            }
            .padding(.top, 10)
            .padding(.bottom, 24)
            .pageMargins()
        }
        .pageChrome()
    }

    private func card(_ console: Console) -> some View {
        let picked = console == chosen
        let shape = RoundedRectangle(cornerRadius: 22)
        return Button {
            model.settings.console = console
            model.back()
        } label: {
            Text(console.look.name).type(.titleMedium)
                .padding(16)
                .frame(maxWidth: .infinity, minHeight: 168, alignment: .bottomLeading)
                .background {
                    LinearGradient(
                        stops: [
                            .init(color: Night.shade.opacity(0.8), location: 0), .init(color: Night.shade.opacity(0.3), location: 0.5),
                            .init(color: Night.shade.opacity(0), location: 0.7),
                        ],
                        startPoint: .leading, endPoint: .trailing
                    )
                }
                .background {
                    CorePicture(name: "\(console)") { renderConsole(console: console, width: $0, height: $1) }
                        .accessibilityHidden(true)
                }
                .clipShape(shape)
                .overlay { if picked { shape.strokeBorder(Night.lantern, lineWidth: 2) } }
                .overlay(alignment: .topTrailing) {
                    if picked {
                        Icon.check.view(18, Night.onLantern)
                            .frame(width: 30, height: 30)
                            .background(Night.lantern, in: .rect(cornerRadius: 10))
                            .padding(12)
                    }
                }
        }
        .buttonStyle(PressStyle())
        .accessibilityAddTraits(picked ? .isSelected : [])
    }
}
