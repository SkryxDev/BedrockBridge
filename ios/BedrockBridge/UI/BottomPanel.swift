import SwiftUI

/// A panel that rises from the bottom. It also closes by dragging it down or tapping outside.
struct BottomPanel<Content: View>: View {
    let visible: Bool
    let onDismiss: () -> Void
    @ViewBuilder let content: () -> Content

    @Environment(\.animations) private var animations
    @State private var pulled: CGFloat = 0

    private var motion: Animation? { animations ? .spring(duration: 0.38, bounce: 0) : nil }

    var body: some View {
        GeometryReader { screen in
            let safe = screen.safeAreaInsets
            ZStack(alignment: .bottom) {
                if visible {
                    Night.scrim.opacity(0.62)
                        .onTapGesture(perform: onDismiss)
                        .accessibilityHidden(true)
                        .transition(.opacity)
                    card(bottom: safe.bottom)
                        // A bit of the page always stays uncovered, to tap and close.
                        .frame(maxHeight: screen.size.height + safe.bottom - 24, alignment: .bottom)
                        .transition(.move(edge: .bottom))
                }
            }
            .frame(width: screen.size.width + safe.leading + safe.trailing, height: screen.size.height + safe.top + safe.bottom, alignment: .bottom)
            .ignoresSafeArea()
        }
        .ignoresSafeArea(.keyboard)
        .animation(motion, value: visible)
        .onChange(of: visible) { _, now in if now { pulled = 0 } }
    }

    private func card(bottom: CGFloat) -> some View {
        // If the text is very large the content does not fit and must scroll.
        ViewThatFits(in: .vertical) {
            body(bottom)
            ScrollView { body(bottom) }
        }
        .frame(maxWidth: 640)
        .background(Night.bedrock)
        .clipShape(.rect(topLeadingRadius: 28, topTrailingRadius: 28))
        .offset(y: max(0, pulled))
        .gesture(
            DragGesture(minimumDistance: 8, coordinateSpace: .global)
                .onChanged { pulled = $0.translation.height }
                .onEnded { drag in
                    if drag.predictedEndTranslation.height > 150 { onDismiss() } else { withAnimation(motion) { pulled = 0 } }
                }
        )
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isModal)
        .accessibilityAction(.escape, onDismiss)
    }

    private func body(_ bottom: CGFloat) -> some View {
        content().padding(.bottom, max(bottom, 8) + 6)
    }
}

struct PanelHandle: View {
    var body: some View {
        Capsule().fill(Night.textOnPicture.opacity(0.8)).frame(width: 36, height: 4).padding(.vertical, 10).accessibilityHidden(true)
    }
}
