import SwiftUI

/// The window's own controls, each put where it belongs in the day and drawn in its theme: the day shown at the top,
/// the view over the stats it counts, starting a timer beside what's on now, and the window's own (undo, redo,
/// settings) in the top corner.
public struct DayControls {
    /// Goes back and forth between days, at the top left.
    public var day: ((MoodTheme) -> AnyView)?
    /// Switches between views of the day (Activity, Body…), over the stats.
    public var track: ((MoodTheme) -> AnyView)?
    /// Starts a timer, beside what's on now.
    public var timer: ((MoodTheme) -> AnyView)?
    /// The window's own, at the top right.
    public var corner: ((MoodTheme) -> AnyView)?

    public init(
        day: ((MoodTheme) -> AnyView)? = nil, track: ((MoodTheme) -> AnyView)? = nil,
        timer: ((MoodTheme) -> AnyView)? = nil, corner: ((MoodTheme) -> AnyView)? = nil
    ) {
        self.day = day
        self.track = track
        self.timer = timer
        self.corner = corner
    }
}
