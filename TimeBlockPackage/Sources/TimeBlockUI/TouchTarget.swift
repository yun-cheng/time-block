import SwiftUI

extension EnvironmentValues {
    /// How wide `touchTarget` makes a control: less than 44 points in a row with no room for it.
    @Entry public var touchWidth: CGFloat = 44
}

extension View {
    /// Room for a finger on iOS, where a control smaller than 44 points is easy to miss: the view keeps its size in the
    /// middle of a target at least 44 points high, and `touchWidth` wide. A pointer needs none, so on the Mac it's as it
    /// was.
    public func touchTarget() -> some View { modifier(TouchTarget()) }

    /// Moves the view out by the room `touchTarget` puts beside a control `width` points wide at that end of it, so the
    /// control itself lines up with what's above and below it.
    public func touchOverhang(_ edge: Edge.Set, around width: CGFloat) -> some View {
        modifier(TouchOverhang(edge: edge, width: width))
    }

    /// As big as it wants to be, up to `width`, where it's squeezed instead of drawn past it.
    func fitted(toWidth width: CGFloat) -> some View {
        FittedLayout(width: width) { self }
    }
}

private struct TouchTarget: ViewModifier {
    @Environment(\.touchWidth) private var width

    func body(content: Content) -> some View {
        #if os(iOS)
        content
            .frame(minWidth: width, minHeight: 44)
            .contentShape(Rectangle())
        #else
        content
        #endif
    }
}

private struct TouchOverhang: ViewModifier {
    let edge: Edge.Set
    let width: CGFloat
    @Environment(\.touchWidth) private var touchWidth

    func body(content: Content) -> some View {
        #if os(iOS)
        content.padding(edge, -max(0, touchWidth - width) / 2)
        #else
        content
        #endif
    }
}

/// Lays its view out at its natural size, or in `width` when that's less.
private struct FittedLayout: Layout {
    let width: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        subviews.first?.sizeThatFits(fitting(subviews)) ?? .zero
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        subviews.first?.place(at: bounds.origin, proposal: fitting(subviews))
    }

    private func fitting(_ subviews: Subviews) -> ProposedViewSize {
        let natural = subviews.first?.sizeThatFits(.unspecified).width ?? 0
        return natural > width ? ProposedViewSize(width: width, height: nil) : .unspecified
    }
}
