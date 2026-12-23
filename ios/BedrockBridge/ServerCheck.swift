import Foundation

/// What is known about a server without starting anything.
enum ServerCheck: Equatable {
    case running
    case online(ServerInfo)
    case offline(String)
}

func askServer(_ address: String) async -> ServerCheck {
    let answer = await offMain { Result { try checkServer(address: address) } }
    return switch answer {
    case .success(let info): .online(info)
    case .failure(let error): .offline(error.explanation)
    }
}

/// The core answers when it is done, even seconds later: it is awaited away from Swift's threads.
func offMain<Value: Sendable>(_ work: @escaping @Sendable () -> Value) async -> Value {
    await withCheckedContinuation { waiting in
        DispatchQueue.global(qos: .userInitiated).async { waiting.resume(returning: work()) }
    }
}

extension Error {
    /// The core's messages are already written for people.
    var explanation: String {
        switch self as? BridgeError {
        case .Failed(let message): message
        case nil: localizedDescription
        }
    }
}

extension String {
    /// The core's messages are fragments: here they become full sentences.
    var asSentence: String {
        let start = prefix(1).uppercased() + dropFirst()
        guard let last = start.last else { return start }
        return ".?!".contains(last) ? start : start + "."
    }
}

/// The text for a key of Localizable.xcstrings, in the phone's language.
func tr(_ text: LocalizedStringResource) -> String { String(localized: text) }
