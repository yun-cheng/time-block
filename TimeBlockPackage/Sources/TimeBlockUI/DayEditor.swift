import SwiftUI
import TimeBlockKit

/// Lets the day view log blocks: select blocks, then open the activities with the + beside them and click one. A
/// selection stays until you click off the blocks, so its activity can be changed again. With the Add tool picked, or
/// ⌘ held, an activity is added to what the blocks hold instead, or comes off where they all hold it; the Add tool goes
/// back to Normal once it has. Clicking one card of blocks holding several activities selects just that activity
/// (`layer`), and what's done to the selection is done to it alone. Selected blocks that are logged can be given a note
/// or dragged somewhere else, and a selection of one activity can be dragged longer or shorter by its ends. Delete
/// clears a selection.
///
/// Each edit is given the activity it's limited to, or nil for everything the blocks hold.
public struct DayEditor {
    /// Whether activities replace what blocks hold or are added to it.
    public var tool: Binding<Tool>
    public var selection: Binding<Range<Int>?>
    /// The one activity of the selection picked out, or nil for all it holds.
    public var layer: Binding<String?>
    /// Logs a range as an activity alone, or clears it.
    public var paint: (Range<Int>, Brush, String?) -> Void
    /// Writes a note on the logged blocks of a range, or takes it off with nil.
    public var annotate: ((Range<Int>, String?, String?) -> Void)?
    /// Stars or unstars a category.
    public var toggleFavorite: ((String) -> Void)?
    /// Moves the ends of a run of one activity: logs the blocks it takes in and clears the ones it lets go.
    public var resize: ((Range<Int>, Range<Int>, String?) -> Void)?
    /// Moves what a range holds some blocks along, clearing the blocks it leaves.
    public var move: ((Range<Int>, Int, String?) -> Void)?
    /// Adds a category to what a range holds, or takes it off when every block holds it. Without it there's
    /// no adding.
    public var toggle: ((Range<Int>, String) -> Void)?

    public init(
        tool: Binding<Tool> = .constant(.normal), selection: Binding<Range<Int>?>, layer: Binding<String?> = .constant(nil),
        paint: @escaping (Range<Int>, Brush, String?) -> Void, toggle: ((Range<Int>, String) -> Void)? = nil,
        annotate: ((Range<Int>, String?, String?) -> Void)? = nil, toggleFavorite: ((String) -> Void)? = nil,
        resize: ((Range<Int>, Range<Int>, String?) -> Void)? = nil, move: ((Range<Int>, Int, String?) -> Void)? = nil
    ) {
        self.tool = tool
        self.selection = selection
        self.layer = layer
        self.paint = paint
        self.toggle = toggle
        self.annotate = annotate
        self.toggleFavorite = toggleFavorite
        self.resize = resize
        self.move = move
    }

    /// The activity an edit of `range` is limited to: the one picked out, when `range` is the selection.
    private func layer(for range: Range<Int>) -> String? {
        range == selection.wrappedValue ? layer.wrappedValue : nil
    }

    /// The grid picked out `range`: select it.
    func dragged(_ range: Range<Int>) {
        select(range)
    }

    /// One card of a stack was clicked: select its activity's run, that activity alone.
    func selectLayer(_ range: Range<Int>, _ categoryID: String) {
        select(range, layer: categoryID)
    }

    /// A chip was clicked: log the selection with it, keeping it selected. With one activity picked out, it's that one
    /// that's replaced, and the new one is picked out in its place.
    func chose(_ choice: Brush) {
        guard let range = selection.wrappedValue else { return }
        let picked = layer(for: range)
        paint(range, choice, picked)
        if picked != nil { layer.wrappedValue = choice.categoryID }
    }

    /// A chip was clicked while adding: add it to the selection's activities or take it off.
    func toggled(_ categoryID: String) {
        guard let range = selection.wrappedValue else { return }
        toggle?(range, categoryID)
        // The activity picked out is held throughout, so it was just taken off.
        if layer.wrappedValue == categoryID { layer.wrappedValue = nil }
        // Adding is one go: the Add tool goes back to Normal once it has added (or taken off).
        if tool.wrappedValue == .add { tool.wrappedValue = .normal }
    }

    func deselect() {
        select(nil)
    }

    /// Clear was picked from the grid's right-click menu: empty `range`, or take `picked` off it, keeping a selection as
    /// it was.
    func clear(_ range: Range<Int>, layer picked: String?) {
        paint(range, .clear, picked)
        if picked != nil, picked == layer(for: range) { layer.wrappedValue = nil }
    }

    /// Delete was pressed: empty the selection, or take the activity picked out of it off, keeping it selected.
    func clearSelection() {
        if let range = selection.wrappedValue { clear(range, layer: layer(for: range)) }
    }

    /// An end of the selection was dragged: move the run's end there, and select it as it is now.
    func resized(_ range: Range<Int>, to newRange: Range<Int>) {
        resize?(range, newRange, layer(for: range))
        selection.wrappedValue = newRange
    }

    /// The selection was dragged `offset` blocks along: move what it holds there, and select it there.
    func moved(_ range: Range<Int>, by offset: Int) {
        move?(range, offset, layer(for: range))
        selection.wrappedValue = range.lowerBound + offset..<range.upperBound + offset
    }

    /// Writes a note on the logged blocks of `range`, on the activity picked out when it's the selection.
    func annotated(_ range: Range<Int>, _ note: String?) {
        annotate?(range, note, layer(for: range))
    }

    private func select(_ range: Range<Int>?, layer categoryID: String? = nil) {
        selection.wrappedValue = range
        layer.wrappedValue = categoryID
    }
}
