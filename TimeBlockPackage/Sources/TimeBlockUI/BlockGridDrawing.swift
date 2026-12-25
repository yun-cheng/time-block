import SwiftUI
import TimeBlockKit

extension BlockGridView {
    /// The grid at `time` on the animation clock, 0 for a still frame; without `drawsRing`, the current block's ring is
    /// left for a `PulsingRing` over it.
    func draw(in context: inout GraphicsContext, size: CGSize, time: Double, drawsRing: Bool) {
        let perRow = Schedule.blocksPerHour
        let grid = layout(size: size)
        let rows = grid.rows
        guard !rows.isEmpty else { return }

        let mood = snapshot.mood
        let animated = time > 0
        let tick = Int(time * 9)
        let side = grid.side
        let gap = grid.gap
        let radius = grid.radius
        let gridWidth = grid.gridWidth
        let originX = grid.originX
        let originY = grid.originY
        let schedule = snapshot.status.schedule
        let awake = schedule.awakeBlocks
        let offset = schedule.gridOffset
        let visible = snapshot.cells.filter { rows.contains(($0.index + offset) / perRow) }
        let frame = grid.frame
        let preview = preview
        let edited = edited

        if showsHourLabels {
            let fontSize = min(11, max(7, side * 0.8))
            for row in rows {
                let first = row * perRow - offset
                let text = Text(String(format: "%02d", schedule.hour(ofRow: row)))
                    .font(.system(size: fontSize, weight: .medium, design: mood >= .uneasy ? .monospaced : .rounded))
                    .foregroundColor(first >= awake ? theme.accent : theme.secondaryText)
                let y = grid.y(ofRow: row) + side / 2
                context.draw(text, at: CGPoint(x: originX - 6, y: y), anchor: .trailing)
            }
            // Over the column each starts.
            for minute in snapshot.grid.labeledMinutes {
                let column = minute / Schedule.blockMinutes
                let text = Text(String(format: "%02d", minute))
                    .font(.system(size: fontSize, weight: .medium, design: mood >= .uneasy ? .monospaced : .rounded))
                    .foregroundColor(theme.secondaryText)
                let x = grid.x(ofColumn: column) + side / 2
                context.draw(text, at: CGPoint(x: x, y: originY - grid.headerHeight / 2))
            }
        }

        for cell in visible {
            var rect = frame(cell.index)
            var angle = 0.0
            if mood == .nightmare && cell.phase != .future {
                // A few blocks twitch when animated; the rest just sit crooked.
                let seed = animated && noise(cell.index, 99) < 0.15 ? tick : 0
                rect = rect.offsetBy(
                    dx: (noise(cell.index, 1 + seed) - 0.5) * side * 0.3,
                    dy: (noise(cell.index, 2 + seed) - 0.5) * side * 0.3)
                angle = (noise(cell.index, 3 + seed) - 0.5) * 0.5
            }
            let path = Path(roundedRect: rect, cornerRadius: radius)
                .rotated(by: angle, around: CGPoint(x: rect.midX, y: rect.midY))

            // A block an edit is being dragged over shows what it would end up as.
            let shown = preview[cell.index].map(cell.holding) ?? cell
            // Several activities at once are stacked as cards (see `cards`), three at most drawn.
            // They spread apart under the pointer, and while one of them is the selection, so each can be clicked.
            let depth = min(shown.layers.count, 3)
            let isSpread = isSpread(cell.index, depth: depth)
            let stack = shown.layers.isEmpty
                ? [shown] : (shown.layers.count - depth + 1...shown.layers.count).map { shown.holding(Array(shown.layers.prefix($0))) }
            let cards = Self.cards(in: rect, count: stack.count, spread: isSpread)
            let center = CGPoint(x: rect.midX, y: rect.midY)
            let cardRadius = min(radius, (cards.first?.width ?? side) * 0.3)
            /// The outline of the card holding `layer`, or of the whole block.
            let outline = { (layer: String?) -> Path in
                guard let layer, depth > 1, let level = stack.firstIndex(where: { $0.categoryID == layer }) else { return path }
                return Path(roundedRect: cards[level], cornerRadius: cardRadius).rotated(by: angle, around: center)
            }
            for (level, layer) in stack.enumerated() {
                let card = cards[level]
                let cardPath = Path(roundedRect: card, cornerRadius: depth > 1 ? cardRadius : radius).rotated(by: angle, around: center)
                if level > 0 {
                    // A sliver of the grid between a card and the ones under it, so two of one color still read as two.
                    var knockout = context
                    knockout.blendMode = .clear
                    let edge = max(1, side * 0.07)
                    knockout.fill(
                        Path(roundedRect: CGRect(x: card.minX - edge, y: card.minY - edge, width: card.width + edge, height: card.height + edge),
                             cornerRadius: cardRadius)
                            .rotated(by: angle, around: center),
                        with: .color(.black))
                }
                switch theme.paint(for: layer, categories: snapshot.categories) {
                case .solid(let color):
                    if mood == .nightmare && cell.phase == .past && noise(cell.index, 5) < 0.1 {
                        // Dead block: only the outline is left.
                        context.stroke(cardPath, with: .color(color.opacity(0.6)), lineWidth: max(1, side * 0.08))
                    } else {
                        context.fill(cardPath, with: .color(color))
                    }
                case .planned(let color, let dashed):
                    let line = max(1, side * 0.1)
                    context.fill(cardPath, with: .color(color.opacity(0.18)))
                    context.stroke(
                        Path(roundedRect: card.insetBy(dx: line / 2, dy: line / 2), cornerRadius: depth > 1 ? cardRadius : radius)
                            .rotated(by: angle, around: center),
                        with: .color(color.opacity(0.9)),
                        style: StrokeStyle(lineWidth: line, dash: dashed ? [line * 1.6, line * 1.2] : []))
                case .empty(let color):
                    context.fill(cardPath, with: .color(color))
                }
            }

            if onDrag != nil {
                // While an edit is dragged, the blocks it's put on are outlined, showing what they'd end up as. A
                // selection, or a drag making one, is washed over as well.
                let line = max(1.5, side * 0.12)
                // With one activity of a stack picked out, it's that card that's outlined.
                if let edited {
                    if edited.contains(cell.index) {
                        context.stroke(outline(brush == nil ? selectedLayer : nil), with: .color(theme.text), lineWidth: line)
                    }
                } else if let dragged, dragged.contains(cell.index) {
                    context.fill(path, with: .color(theme.text.opacity(0.2)))
                    context.stroke(path, with: .color(theme.text), lineWidth: line)
                } else if dragged == nil, selection?.contains(cell.index) == true {
                    let target = outline(selectedLayer)
                    context.fill(target, with: .color(theme.text.opacity(0.2)))
                    context.stroke(target, with: .color(theme.text), lineWidth: line)
                } else if brush == nil, drag == nil, let hoveredTarget, hoveredTarget.range.contains(cell.index) {
                    // The stretch of one category (or one gap) under the pointer.
                    context.stroke(outline(hoveredTarget.layer), with: .color(theme.text.opacity(0.75)), lineWidth: line)
                }
            }

            if drawsRing, cell.phase == .current {
                drawRing(around: cell.index, in: &context, layout: grid, time: time)
            }
        }

        if onDrag != nil, let range = handled {
            // A knob at each end of the selection, in the activity's color with a ring, to drag it longer or shorter.
            let points = handlePoints(of: range, layout: grid)
            let diameter = Self.knobDiameter(side: side)
            let color = resizableCategory.flatMap { snapshot.categories[$0] }.map(theme.color(of:)) ?? theme.text
            for point in [points.start, points.end] {
                let rect = CGRect(x: point.x - diameter / 2, y: point.y - diameter / 2, width: diameter, height: diameter)
                context.fill(Path(ellipseIn: rect.offsetBy(dx: 0, dy: 1)), with: .color(.black.opacity(0.35)))
                context.fill(Path(ellipseIn: rect), with: .color(theme.text))
                context.fill(Path(ellipseIn: rect.insetBy(dx: diameter * 0.2, dy: diameter * 0.2)), with: .color(color))
            }
        }

        if mood >= .dread {
            drawDrips(in: &context, cells: visible, side: side, radius: radius, time: time, frame: frame)
        }

        // Bedtime line, once the day has spilled past it. Steps around a bedtime that isn't on the hour.
        let boundary = awake + offset
        let boundaryRow = boundary / perRow
        if snapshot.status.overtimeBlocks > 0, rows.contains(boundaryRow) {
            let column = boundary % perRow
            let top = grid.y(ofRow: boundaryRow) - grid.gap(beforeRow: boundaryRow) / 2
            let bottom = grid.y(ofRow: boundaryRow) + side + grid.gap(beforeRow: boundaryRow + 1) / 2
            let x = grid.x(ofColumn: column) - grid.gap(beforeColumn: column) / 2
            let left = originX - 2
            let right = originX + gridWidth + 2
            let spillsToNextRow = boundary + snapshot.status.overtimeBlocks > (boundaryRow + 1) * perRow
            var line = Path()
            if column == 0 {
                line.move(to: CGPoint(x: left, y: top))
            } else {
                if spillsToNextRow {
                    line.move(to: CGPoint(x: left, y: bottom))
                    line.addLine(to: CGPoint(x: x, y: bottom))
                } else {
                    line.move(to: CGPoint(x: x, y: bottom))
                }
                line.addLine(to: CGPoint(x: x, y: top))
            }
            line.addLine(to: CGPoint(x: right, y: top))
            context.stroke(line, with: .color(theme.accent.opacity(0.8)), style: StrokeStyle(lineWidth: 1, dash: [3, 3]))
        }
    }

    /// Where the current block's ring goes, around the block in the gaps beside it.
    static func ring(around index: Int, layout grid: GridLayout) -> (rect: CGRect, cornerRadius: CGFloat, lineWidth: CGFloat) {
        (grid.frame(index).insetBy(dx: -grid.gap * 0.55, dy: -grid.gap * 0.55), grid.radius + grid.gap * 0.55,
         max(1, grid.gap * 0.45))
    }

    /// The ring around the current block, brightening and dimming as `time` goes on.
    private func drawRing(around index: Int, in context: inout GraphicsContext, layout grid: GridLayout, time: Double) {
        let pulse = time > 0 ? 0.55 + 0.45 * sin(time * 4) : 1
        let ring = Self.ring(around: index, layout: grid)
        context.stroke(
            Path(roundedRect: ring.rect, cornerRadius: ring.cornerRadius),
            with: .color(theme.text.opacity(pulse)), lineWidth: ring.lineWidth)
    }

    private func drawDrips(
        in context: inout GraphicsContext, cells: [BlockCell], side: CGFloat, radius: CGFloat,
        time: Double, frame: (Int) -> CGRect
    ) {
        let animated = time > 0
        let nightmare = snapshot.mood == .nightmare
        for cell in cells where cell.phase != .future && noise(cell.index, 7) < (nightmare ? 0.3 : 0.16) {
            guard case .solid(let color) = theme.paint(for: cell, categories: snapshot.categories) else { continue }
            let rect = frame(cell.index)
            let reach = side * (nightmare ? 2.4 : 1.3) * (0.35 + 0.65 * noise(cell.index, 8))
            let growth = animated ? 0.85 + 0.15 * sin(time * 0.8 + noise(cell.index, 9) * 6) : 1
            let width = side * (0.16 + 0.12 * noise(cell.index, 10))
            let x = rect.minX + rect.width * (0.25 + 0.5 * noise(cell.index, 11)) - width / 2
            let stem = CGRect(x: x, y: rect.maxY - radius, width: width, height: reach * growth + radius)
            context.fill(Path(roundedRect: stem, cornerRadius: width / 2), with: .color(color))
            let drop = width * 1.5
            context.fill(
                Path(ellipseIn: CGRect(x: x + width / 2 - drop / 2, y: stem.maxY - drop * 0.8, width: drop, height: drop * 1.15)),
                with: .color(color))
        }
    }
}

extension Path {
    fileprivate func rotated(by angle: Double, around center: CGPoint) -> Path {
        guard angle != 0 else { return self }
        return applying(
            CGAffineTransform(translationX: center.x, y: center.y)
                .rotated(by: angle)
                .translatedBy(x: -center.x, y: -center.y))
    }
}
