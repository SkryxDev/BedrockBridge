import UIKit

/// The network the console may be on, what can get in its way and the lines that open the log.
@MainActor
enum DeviceReport {
    static let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "?"

    /// Whoever reads the log does not have the phone in hand.
    static var lines: [String] {
        let home = homeAddresses.joined(separator: ", ")
        return [
            "BedrockBridge \(version), core \(coreVersion())",
            "Phone: \(model), iOS \(UIDevice.current.systemVersion)",
            "Home network: \(home.isEmpty ? "none" : home); VPN: \(hasVpn ? "yes" : "no")",
        ]
    }

    static var isOnHomeNetwork: Bool { !homeAddresses.isEmpty }

    /// iOS always keeps a few tunnels for itself: only a real VPN gives an IPv4 address.
    static var hasVpn: Bool {
        addresses.contains { entry in ["utun", "ipsec", "ppp"].contains { entry.interface.hasPrefix($0) } }
    }

    private static var model: String {
        var info = utsname()
        uname(&info)
        return withUnsafeBytes(of: &info.machine) { String(decoding: $0.prefix { $0 != 0 }, as: UTF8.self) }
    }

    /// The addresses on the Wi-Fi or, in the simulator, on the Mac's network.
    private static var homeAddresses: [String] {
        addresses.filter { $0.interface.hasPrefix("en") }.map(\.address)
    }

    private static var addresses: [(interface: String, address: String)] {
        var first: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&first) == 0 else { return [] }
        defer { freeifaddrs(first) }
        return sequence(first: first, next: { $0?.pointee.ifa_next }).compactMap { entry in
            guard let entry = entry?.pointee, let address = entry.ifa_addr,
                  address.pointee.sa_family == UInt8(AF_INET)
            else { return nil }
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            let length = socklen_t(address.pointee.sa_len)
            guard getnameinfo(address, length, &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 else { return nil }
            let text = String(decoding: host.prefix { $0 != 0 }.map(UInt8.init(bitPattern:)), as: UTF8.self)
            return (String(cString: entry.ifa_name), text)
        }
    }
}
