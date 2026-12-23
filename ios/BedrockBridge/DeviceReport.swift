import UIKit

/// Le righe che aprono il registro: chi lo legge non ha il telefono in mano.
@MainActor
enum DeviceReport {
    static var lines: [String] {
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "?"
        return [
            "BedrockBridge \(version), core \(coreVersion())",
            "Telefono: \(model), iOS \(UIDevice.current.systemVersion)",
            "Rete di casa: \(homeAddress ?? "nessuna")",
        ]
    }

    static var isOnHomeNetwork: Bool { homeAddress != nil }

    private static var model: String {
        var info = utsname()
        uname(&info)
        return withUnsafeBytes(of: &info.machine) { String(decoding: $0.prefix { $0 != 0 }, as: UTF8.self) }
    }

    /// L'indirizzo IPv4 sul Wi-Fi o, nel simulatore, sulla rete del Mac.
    private static var homeAddress: String? {
        var first: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&first) == 0 else { return nil }
        defer { freeifaddrs(first) }
        return sequence(first: first, next: { $0?.pointee.ifa_next }).lazy.compactMap { entry -> String? in
            guard let entry = entry?.pointee, let address = entry.ifa_addr,
                  address.pointee.sa_family == UInt8(AF_INET),
                  String(cString: entry.ifa_name).hasPrefix("en")
            else { return nil }
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            let length = socklen_t(address.pointee.sa_len)
            guard getnameinfo(address, length, &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 else { return nil }
            return String(decoding: host.prefix { $0 != 0 }.map(UInt8.init(bitPattern:)), as: UTF8.self)
        }.first
    }
}
