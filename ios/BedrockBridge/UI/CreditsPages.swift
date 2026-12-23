import SwiftUI

struct CreditsPage: View {
    let model: AppModel
    @Environment(\.openURL) private var openURL
    @State private var scrolled = false

    private static let thanks = [("nethernet", "Apache 2.0"), ("tokio", "MIT"), ("UniFFI", "MPL 2.0"), ("JetBrains Mono", "OFL 1.1")]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                BridgeScene(stage: .transferred, frame: .page)
                VStack(alignment: .leading, spacing: 0) {
                    Wordmark().padding(.horizontal, 6)
                    Text("\(tr(.creditsVersion(DeviceReport.version)))\n\(tr(.creditsAuthor)) \(Text(verbatim: "SkryxDev").foregroundStyle(Night.text).fontWeight(.bold))")
                        .type(.bodyMedium, Night.textSoft)
                        .padding(.horizontal, 6).padding(.top, 10).padding(.bottom, 16)
                    RowGroup {
                        LinkRow(title: tr(.licenseTitle), detail: tr(.licenseDetail), first: true) { model.open(.license) }
                        LinkRow(title: tr(.codeTitle), detail: Code.place, external: true) { openURL(Code.url) }
                    }
                    SectionLabel(text: tr(.creditsThanks))
                    RowGroup {
                        VStack(spacing: 0) {
                            ForEach(Self.thanks, id: \.0) { NameAndLicense(name: $0.0, license: $0.1) }
                        }
                        .padding(.horizontal, 16).padding(.top, 10)
                        Button { model.open(.libraries) } label: {
                            Text(.librariesTitle).type(.labelMedium, Night.lantern)
                                .padding(.horizontal, 16).padding(.vertical, 14)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .contentShape(.rect)
                        }
                        .buttonStyle(PressStyle())
                    }
                    Text(.creditsUnofficial).type(.bodySmall, Night.hint)
                        .padding(.horizontal, 6)
                }
                .padding(.bottom, 24)
                .pageMargins()
            }
        }
        .ignoresSafeArea(edges: .top)
        .onScrollGeometryChange(for: Bool.self) { $0.contentOffset.y > 24 } action: { scrolled = $1 }
        .overlay(alignment: .topLeading) {
            BackButton(color: Night.shade.opacity(0.78)).padding(.horizontal, 16).padding(.vertical, 6)
        }
        // The scene reaches the top of the screen: the clock only needs shading once the page moves.
        .pageChrome(shaded: scrolled)
    }
}

private struct NameAndLicense: View {
    let name: String
    let license: String

    var body: some View {
        HStack(spacing: 16) {
            Text(name).type(.labelSmall).frame(maxWidth: .infinity, alignment: .leading)
            Text(license).type(.bodySmall, Night.textSoft)
                .multilineTextAlignment(.trailing)
                .frame(maxWidth: .infinity, alignment: .trailing)
        }
        .frame(minHeight: 28)
        .padding(.vertical, 3)
        .accessibilityElement(children: .combine)
    }
}

struct LicensePage: View {
    var body: some View {
        LongText(title: "GNU GPL 3.0") { ([], licenseText()) }
    }
}

struct LibrariesPage: View {
    var body: some View {
        LongText(title: tr(.librariesTitle)) { (libraries(), libraryLicenses()) }
    }
}

/// Thousands of paragraphs: only those on screen are prepared.
private struct LongText: View {
    let title: String
    let read: @Sendable () -> ([BundledLibrary], [String])
    @State private var libraries: [BundledLibrary] = []
    @State private var text: [String] = []

    var body: some View {
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                PageTitle(title: title)
                ForEach(libraries, id: \.self) { library in
                    NameAndLicense(name: "\(library.name) \(library.version)".trimmingCharacters(in: .whitespaces), license: library.license)
                }
                if !libraries.isEmpty { Color.clear.frame(height: 24) }
                ForEach(text.indices, id: \.self) { index in
                    Text(text[index]).type(.bodySmall, Night.textSoft).textSelection(.enabled).padding(.bottom, 12)
                }
            }
            .padding(.top, 10)
            .padding(.bottom, 24)
            .pageMargins()
        }
        .pageChrome()
        .task { if text.isEmpty { (libraries, text) = await offMain(read) } }
    }
}
