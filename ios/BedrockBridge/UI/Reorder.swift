import SwiftUI

/// The card held down and moved around the list. Its place changes as soon as it is above another one.
@MainActor
@Observable
final class Reorder {
    /// The address of the lifted card.
    private(set) var lifted: String?
    /// Where the lifted card is drawn, in the list: it follows the finger, not its place.
    private(set) var origin = CGPoint.zero
    /// How much the list has to scroll at every frame because the finger is near an edge.
    private(set) var pull: CGFloat = 0

    /// The place of every card, in the list.
    @ObservationIgnored var places: [String: CGRect] = [:]
    /// Where the list starts on the screen: it changes as it scrolls.
    @ObservationIgnored var start = CGPoint.zero { didSet { if moved { follow() } } }
    /// The part of the screen where the list is visible.
    @ObservationIgnored var window = CGRect.zero
    @ObservationIgnored var onMove: (_ address: String, _ place: String) -> Void = { _, _ in }

    @ObservationIgnored private var finger = CGPoint.zero
    @ObservationIgnored private var first = CGPoint.zero
    @ObservationIgnored private var grip = CGSize.zero
    @ObservationIgnored private var moved = false

    var size: CGSize { lifted.flatMap { places[$0]?.size } ?? .zero }

    func lift(_ address: String, at point: CGPoint) {
        guard let place = places[address] else { return }
        (finger, first, moved) = (point, point, false)
        grip = CGSize(width: point.x - start.x - place.minX, height: point.y - start.y - place.minY)
        origin = place.origin
        lifted = address
    }

    func drag(to point: CGPoint) {
        finger = point
        // A finger held still trembles a little.
        if hypot(point.x - first.x, point.y - first.y) > 6 { moved = true }
        if moved { follow() }
    }

    private func follow() {
        guard let lifted else { return }
        origin = CGPoint(x: finger.x - start.x - grip.width, y: finger.y - start.y - grip.height)
        let center = CGPoint(x: origin.x + size.width / 2, y: origin.y + size.height / 2)
        if let place = places.first(where: { $0.key != lifted && $0.value.contains(center) }) { onMove(lifted, place.key) }
        let edge: CGFloat = 96
        let (above, below) = (finger.y - window.minY, window.maxY - finger.y)
        pull = above < edge ? (above - edge) / 8 : below < edge ? (edge - below) / 8 : 0
    }

    /// Returns false if the card never moved: it was only held down.
    func drop(_ motion: Animation?) -> Bool {
        pull = 0
        defer { moved = false }
        guard let lifted, let place = places[lifted] else { return moved }
        withAnimation(motion) { origin = place.origin } completion: { [weak self] in
            if self?.lifted == lifted { self?.lifted = nil }
        }
        return moved
    }
}

/// Holding down and then moving, without getting in the way of the list's scrolling.
struct HoldAndDrag: UIGestureRecognizerRepresentable {
    let onLift: (CGPoint) -> Void
    let onDrag: (CGPoint) -> Void
    let onDrop: () -> Void

    func makeUIGestureRecognizer(context: Context) -> UILongPressGestureRecognizer {
        let recognizer = UILongPressGestureRecognizer()
        recognizer.minimumPressDuration = 0.4
        return recognizer
    }

    func handleUIGestureRecognizerAction(_ recognizer: UILongPressGestureRecognizer, context: Context) {
        let point = context.converter.location(in: .global)
        switch recognizer.state {
        case .began: onLift(point)
        case .changed: onDrag(point)
        case .ended, .cancelled, .failed: onDrop()
        default: break
        }
    }
}
