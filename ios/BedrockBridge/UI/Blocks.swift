import SwiftUI

/// Un pulsante che è un blocco: ha uno spessore, e premendolo affonda.
struct BlockButtonStyle: ButtonStyle {
    enum Tone {
        case lantern, stone

        var face: Color { self == .lantern ? Night.lantern : Color(hex: 0x33425A) }
        var light: Color { self == .lantern ? Night.lanternLight : Color(hex: 0x4C5F7C) }
        var dark: Color { self == .lantern ? Night.lanternDark : Color(hex: 0x1A2434) }
        var label: Color { self == .lantern ? Night.onLantern : Night.text }
    }

    let tone: Tone

    func makeBody(configuration: Configuration) -> some View {
        let sunk = configuration.isPressed ? Pixel.size : 0
        configuration.label
            .font(.headline.bold())
            .foregroundStyle(tone.label)
            .padding(.horizontal, 20)
            .frame(maxWidth: .infinity, minHeight: 56)
            .background {
                ZStack(alignment: .top) {
                    BlockShape().fill(tone.face)
                    tone.light.frame(height: Pixel.size).padding(.horizontal, Pixel.size)
                }
            }
            .offset(y: sunk)
            .background { BlockShape().fill(tone.dark).offset(y: Pixel.size) }
            .padding(.bottom, Pixel.size)
            .contentShape(.rect)
            .sensoryFeedback(.impact(weight: .medium), trigger: configuration.isPressed) { _, pressed in pressed }
    }
}

extension ButtonStyle where Self == BlockButtonStyle {
    static func block(_ tone: BlockButtonStyle.Tone) -> BlockButtonStyle { BlockButtonStyle(tone: tone) }
}

/// Azioni secondarie: testo, con un'area di tocco piena.
struct QuietButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(Night.lantern)
            .opacity(configuration.isPressed ? 0.6 : 1)
            .padding(.horizontal, 10)
            .frame(minHeight: 44)
            .contentShape(.rect)
    }
}

struct Panel<Content: View>: View {
    var color = Night.panel
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 6) { content }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(color, in: BlockShape())
    }
}

/// Il campo dell'indirizzo, incassato nella roccia come la casella di un inventario.
struct AddressSlot: View {
    @Binding var text: String
    let error: String?
    var focus: FocusState<Bool>.Binding
    let onSubmit: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Indirizzo del server")
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(Night.textSoft)
                .accessibilityHidden(true)
            TextField("Indirizzo del server", text: $text, prompt: Text(verbatim: "play.esempio.it:19132").foregroundStyle(Night.hint))
                .font(.body.monospaced())
                .foregroundStyle(Night.text)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .keyboardType(.URL)
                .submitLabel(.go)
                .focused(focus)
                .onSubmit(onSubmit)
                .padding(.horizontal, 16)
                .frame(minHeight: 54)
                .background {
                    BlockShape().fill(error != nil ? Night.alarm : focus.wrappedValue ? Night.lantern : Night.panelLight)
                    BlockShape(inset: Pixel.size / 2).fill(Night.slot)
                }
                .contentShape(.rect)
                .onTapGesture { focus.wrappedValue = true }
            Text(error ?? "Se non scrivi la porta uso 19132.")
                .font(.subheadline)
                .foregroundStyle(error == nil ? Night.textSoft : Night.alarm)
        }
    }
}
