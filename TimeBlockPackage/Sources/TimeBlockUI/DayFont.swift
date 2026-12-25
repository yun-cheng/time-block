import SwiftUI

extension View {
    /// The system font at `size` points, bigger or smaller with the text size set on an iPhone or iPad. The day around it
    /// is laid out to the block, so it only goes as far as the `dynamicTypeSize` range the day is given.
    public func dayFont(_ size: CGFloat, weight: Font.Weight = .regular, design: Font.Design = .default) -> some View {
        modifier(DayFont(size: size, weight: weight, design: design))
    }
}

private struct DayFont: ViewModifier {
    let size: CGFloat
    let weight: Font.Weight
    let design: Font.Design
    #if os(iOS)
    /// In hundredths, since what's scaled is rounded to a pixel.
    @ScaledMetric(relativeTo: .body) private var percent: CGFloat = 100
    #else
    private let percent: CGFloat = 100
    #endif

    func body(content: Content) -> some View {
        content.font(.system(size: size * percent / 100, weight: weight, design: design))
    }
}
