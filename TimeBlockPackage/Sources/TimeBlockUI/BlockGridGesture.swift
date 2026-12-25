#if canImport(AppKit)
import AppKit
#endif
import SwiftUI
import TimeBlockKit

extension BlockGridView {
    /// Selects blocks with a click or a drag, or drags the selection or either end of it; with a brush, paints.
    func paintGesture(size: CGSize) -> some Gesture {
        DragGesture(minimumDistance: 0)
            .onChanged { value in
                // A drag cut off never ends, as when a long press opens the menu or a scroll takes over: start afresh
                // rather than carry on from where it was.
                if value.startLocation != dragOrigin {
                    dragOrigin = value.startLocation
                    drag = nil
                    moving = nil
                    resizing = nil
                }
                pointerX = value.location.x
                let layout = layout(size: size)
                let count = snapshot.cells.count
                // A press on a handle that moves drags that end; one that doesn't is an ordinary click.
                if resizing == nil, drag.map({ $0.start == $0.end }) ?? true,
                   hypot(value.translation.width, value.translation.height) >= 3, let selection,
                   let end = handle(at: value.startLocation, layout: layout) {
                    resizing = (end, selection)
                    drag = nil
                }
                // So does a press inside a selection that can be moved: it moves it.
                if resizing == nil, moving == nil, isMovable, let drag, drag.start == drag.end,
                   hypot(value.translation.width, value.translation.height) >= 3, selection?.contains(drag.start) == true {
                    moving = (drag.start, 0)
                    self.drag = nil
                }
                if let moving, let selection {
                    // It stops at either end of the day.
                    guard let index = layout.index(at: value.location, count: count, clamped: true) else { return }
                    let offset = min(max(index - moving.from, -selection.lowerBound), count - selection.upperBound)
                    self.moving = (moving.from, offset)
                    return
                }
                if let resizing, let selection {
                    // Drag an end past the other and it stops there: a run is at least one block.
                    guard let index = layout.index(at: value.location, count: count, clamped: true) else { return }
                    let range = switch resizing.end {
                    case .start: min(index, selection.upperBound - 1)..<selection.upperBound
                    case .end: selection.lowerBound..<max(index + 1, selection.lowerBound + 1)
                    }
                    self.resizing = (resizing.end, range)
                    return
                }
                guard let start = drag?.start ?? layout.index(at: value.startLocation, count: count, clamped: false),
                      let end = layout.index(at: value.location, count: count, clamped: true)
                else { return }
                drag = (start, end)
            }
            .onEnded { value in
                defer {
                    drag = nil
                    dragOrigin = nil
                }
                if let moving {
                    self.moving = nil
                    if let selection, moving.offset != 0 { onMove?(selection, moving.offset) }
                    return
                }
                if let resizing {
                    self.resizing = nil
                    if let selection, resizing.range != selection { onResize?(selection, resizing.range) }
                    return
                }
                guard let dragged else {
                    onDeselect?()
                    return
                }
                if brush != nil {
                    onDrag?(dragged)
                } else if dragged.count == 1 {
                    let index = dragged.lowerBound
                    let now = Date()
                    let isDouble = lastClick.map {
                        $0.index == index && now.timeIntervalSince($0.time) < Self.doubleClickInterval
                    } ?? false
                    lastClick = isDouble ? nil : (index, now)
                    if isDouble {
                        onDrag?(dragged)
                    } else if let card = layer(at: value.startLocation, in: index, layout: layout(size: size)) {
                        // A card of a stack: its activity's run, or nothing when that's what was selected.
                        let target = snapshot.target(at: index, card: card)
                        if selection == target.range, selectedLayer == target.layer { onDeselect?() } else { select(target) }
                    } else if let selection, selection.contains(index) {
                        onDeselect?()
                    } else {
                        select(snapshot.target(at: index))
                    }
                } else if dragged == selection {
                    onDeselect?()
                } else {
                    onDrag?(dragged)
                }
            }
    }

    /// Selects what a click picked out: one activity of the blocks, or everything they hold.
    private func select(_ target: (range: Range<Int>, layer: String?)) {
        if let layer = target.layer, let onSelectLayer {
            onSelectLayer(target.range, layer)
        } else {
            onDrag?(target.range)
        }
    }

    private static var doubleClickInterval: TimeInterval {
        #if canImport(AppKit)
        NSEvent.doubleClickInterval
        #else
        0.4
        #endif
    }
}
