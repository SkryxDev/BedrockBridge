import SwiftUI

/// The app's icons, drawn with the same strokes as on Android.
enum Icon: String {
    case plus, close, back, forward, external, check, pencil, picture, share, trash, play, gear

    func view(_ size: CGFloat, _ color: Color) -> some View {
        Image("Icons/\(rawValue)").resizable().frame(width: size, height: size).foregroundStyle(color).accessibilityHidden(true)
    }
}

/// A control answers the finger by lightening slightly.
struct PressStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.opacity(configuration.isPressed ? 0.7 : 1)
    }
}

/// A square button with just an icon.
struct IconTile: View {
    let icon: Icon
    let label: String
    var size: CGFloat = 48
    var color = Night.tile
    var tint = Night.text
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            icon.view(size * 0.48, tint)
                .frame(width: size, height: size)
                .background(color, in: .rect(cornerRadius: size / 3))
        }
        .buttonStyle(PressStyle())
        .accessibilityLabel(label)
    }
}

struct BackButton: View {
    var color = Night.tile
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        IconTile(icon: .back, label: tr(.back), size: 46, color: color) { dismiss() }
    }
}

/// The look of the main button.
struct MainLabel: View {
    let text: String

    var body: some View {
        Text(text).type(.labelLarge, Night.onLantern)
            .padding(.horizontal, 18).padding(.vertical, 8)
            .frame(maxWidth: .infinity, minHeight: 60)
            .background(Night.lantern, in: .rect(cornerRadius: 20))
    }
}

/// A page's main action: there is only one.
struct MainButton: View {
    let text: String
    let action: () -> Void

    var body: some View {
        Button(action: action) { MainLabel(text: text) }.buttonStyle(PressStyle())
    }
}

/// The look of secondary buttons.
struct SoftLabel: View {
    let text: String
    var tint = Night.text
    var wide = false

    var body: some View {
        Text(text).type(.labelMedium, tint)
            .multilineTextAlignment(.center)
            .padding(.horizontal, 18).padding(.vertical, 8)
            .frame(minWidth: 88, maxWidth: wide ? .infinity : nil, minHeight: 46)
            .background(Night.button, in: .rect(cornerRadius: 16))
    }
}

struct SoftButton: View {
    let text: String
    var tint = Night.text
    var wide = false
    let action: () -> Void

    var body: some View {
        Button(action: action) { SoftLabel(text: text, tint: tint, wide: wide) }.buttonStyle(PressStyle())
    }
}

/// A text field with its label above.
struct Field<Slot: Hashable>: View {
    let label: String
    let hint: String
    @Binding var text: String
    let slot: Slot
    let focus: FocusState<Slot?>.Binding
    var wrong = false

    var body: some View {
        let focused = focus.wrappedValue == slot
        VStack(alignment: .leading, spacing: 6) {
            Text(label).type(.labelSmall, Night.textSoft).accessibilityHidden(true)
            TextField(label, text: $text, prompt: Text(hint).foregroundStyle(Night.hint))
                .type(.bodyLarge)
                .focused(focus, equals: slot)
                .accessibilityLabel(label)
                .padding(.horizontal, 16)
                .frame(minHeight: 56)
                .background(Night.panel, in: .rect(cornerRadius: 18))
                .overlay {
                    RoundedRectangle(cornerRadius: 18)
                        .strokeBorder(wrong ? Night.alarm : focused ? Night.lantern : Night.line, lineWidth: wrong || focused ? 2 : 1)
                }
                .contentShape(.rect)
                .onTapGesture { focus.wrappedValue = slot }
        }
    }
}

// MARK: Pages

/// A secondary page: back, title and scrolling content.
struct SubPage<Content: View>: View {
    let title: String
    @ViewBuilder let content: Content

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                PageTitle(title: title)
                content
            }
            .padding(.top, 10)
            .padding(.bottom, 24)
            .pageMargins()
        }
        .pageChrome()
    }
}

struct PageTitle: View {
    let title: String

    var body: some View {
        HStack(spacing: 14) {
            BackButton()
            Text(title).type(.headlineMedium).accessibilityAddTraits(.isHeader)
        }
        .padding(.bottom, 20)
    }
}

extension View {
    func pageMargins(_ sides: CGFloat = 16) -> some View {
        frame(maxWidth: 600 - 2 * sides, alignment: .leading).padding(.horizontal, sides).frame(maxWidth: .infinity)
    }

    /// What every page has in common: the background, a readable clock and no system bar.
    func pageChrome(shaded: Bool = true) -> some View {
        frame(maxWidth: .infinity, maxHeight: .infinity)
            .background(Night.bedrock)
            .overlay(alignment: .top) {
                // What scrolls away must not end up under the clock.
                if shaded { Color.clear.frame(height: 0).background(Night.bedrock.opacity(0.92), ignoresSafeAreaEdges: .top) }
            }
            .background(SwipeBack())
            .toolbar(.hidden, for: .navigationBar)
    }
}

/// Without the system bar iOS turns off the swipe to go back: here it is turned on again.
private struct SwipeBack: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> Controller { Controller() }
    func updateUIViewController(_ controller: Controller, context: Context) {}

    final class Controller: UIViewController, UIGestureRecognizerDelegate {
        override func viewDidAppear(_ animated: Bool) {
            super.viewDidAppear(animated)
            guard let gesture = navigationController?.interactivePopGestureRecognizer else { return }
            gesture.delegate = self
            gesture.isEnabled = true
        }

        func gestureRecognizerShouldBegin(_ gesture: UIGestureRecognizer) -> Bool {
            (navigationController?.viewControllers.count ?? 0) > 1
        }
    }
}

// MARK: Rows

struct SectionLabel: View {
    let text: String

    var body: some View {
        Text(text).type(.bodySmall, Night.textSoft)
            .padding(.horizontal, 6)
            .padding(.bottom, 7)
            .accessibilityAddTraits(.isHeader)
    }
}

/// Rows gathered in a card.
struct RowGroup<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 0) { content }
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(Night.panel)
            .clipShape(.rect(cornerRadius: 22))
            .padding(.bottom, 18)
    }
}

struct Row<Lead: View, End: View>: View {
    let title: String
    var detail: String?
    var first = false
    var tint = Night.text
    @ViewBuilder var lead: Lead
    @ViewBuilder var end: End

    var body: some View {
        HStack(spacing: 12) {
            lead
            VStack(alignment: .leading, spacing: 0) {
                Text(title).type(.titleSmall, tint)
                if let detail { Text(detail).type(.bodySmall, Night.textSoft) }
            }
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            end
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 9)
        .frame(minHeight: 62)
        .contentShape(.rect)
        .overlay(alignment: .top) { if !first { Night.divider.frame(height: 1) } }
    }
}

extension Row where Lead == EmptyView {
    init(title: String, detail: String? = nil, first: Bool = false, @ViewBuilder end: () -> End) {
        self.init(title: title, detail: detail, first: first, lead: { EmptyView() }, end: end)
    }
}

extension Row where End == EmptyView {
    init(title: String, detail: String? = nil, first: Bool = false, tint: Color = Night.text, @ViewBuilder lead: () -> Lead) {
        self.init(title: title, detail: detail, first: first, tint: tint, lead: lead, end: { EmptyView() })
    }
}

/// A row that leads to another page, or out of the app if `external`.
struct LinkRow: View {
    let title: String
    var detail: String?
    var first = false
    var external = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Row(title: title, detail: detail, first: first) {
                (external ? Icon.external : .forward).view(18, external ? Night.lantern : Night.hint)
            }
        }
        .buttonStyle(PressStyle())
    }
}

struct SwitchRow: View {
    let title: String
    let detail: String
    @Binding var isOn: Bool
    var first = false

    var body: some View {
        Toggle(isOn: $isOn) { Text(title) }
            .toggleStyle(RowToggle(title: title, detail: detail, first: first))
            .accessibilityHint(detail)
    }
}

private struct RowToggle: ToggleStyle {
    let title: String
    let detail: String
    let first: Bool

    func makeBody(configuration: Configuration) -> some View {
        let on = configuration.isOn
        Button { configuration.isOn.toggle() } label: {
            Row(title: title, detail: detail, first: first) {
                Capsule().fill(on ? Night.lantern : Night.line)
                    .frame(width: 50, height: 30)
                    .overlay(alignment: on ? .trailing : .leading) {
                        Circle().fill(on ? Night.onLantern : Night.textSoft).frame(width: 22, height: 22).padding(4)
                    }
                    .animation(.snappy(duration: 0.2), value: on)
            }
        }
        .buttonStyle(.plain)
    }
}
