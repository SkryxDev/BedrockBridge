import ImageIO
import UIKit
import UniformTypeIdentifiers

/// The photos chosen as backgrounds: shrunken copies, which stay even if the original goes away.
enum Photos {
    private static let longestSide = 1440
    private static let quality = 0.88
    private static let folder = URL.applicationSupportDirectory.appending(path: "backgrounds")
    @MainActor private static let opened = NSCache<NSString, UIImage>()

    /// Copies the photo into the app and returns the file's name.
    static func add(_ data: Data) async -> String? {
        await offMain {
            let options = [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceCreateThumbnailWithTransform: true,
                kCGImageSourceThumbnailMaxPixelSize: longestSide,
            ] as CFDictionary
            guard let source = CGImageSourceCreateWithData(data as CFData, nil),
                  let photo = CGImageSourceCreateThumbnailAtIndex(source, 0, options)
            else { return nil }
            try? FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            let name = "\(UUID().uuidString).jpg"
            let type = UTType.jpeg.identifier as CFString
            guard let file = CGImageDestinationCreateWithURL(folder.appending(path: name) as CFURL, type, 1, nil)
            else { return nil }
            CGImageDestinationAddImage(file, photo, [kCGImageDestinationLossyCompressionQuality: quality] as CFDictionary)
            return CGImageDestinationFinalize(file) ? name : nil
        }
    }

    @MainActor
    static func ready(_ name: String) -> UIImage? { opened.object(forKey: name as NSString) }

    @MainActor
    static func load(_ name: String) async -> UIImage? {
        if let photo = ready(name) { return photo }
        let path = folder.appending(path: name).path
        guard let photo = await offMain({ UIImage(contentsOfFile: path)?.preparingForDisplay() }) else { return nil }
        opened.setObject(photo, forKey: name as NSString)
        return photo
    }

    /// Deletes the photos no server uses any more.
    static func keepOnly(_ used: Set<String>) async {
        await offMain {
            let files = (try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? []
            for file in files where !used.contains(file.lastPathComponent) { try? FileManager.default.removeItem(at: file) }
        }
    }
}
