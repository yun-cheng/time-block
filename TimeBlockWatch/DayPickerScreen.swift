import SwiftUI
import TimeBlockKit

/// Goes to any day, picked on the system's wheels: a month of days to tap would be too small for a finger here.
struct DayPickerScreen: View {
    let model: AppModel
    let close: () -> Void
    @State private var date: Date

    init(model: AppModel, close: @escaping () -> Void) {
        self.model = model
        self.close = close
        _date = State(initialValue: DayID.date(model.shownDay) ?? .now)
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 8) {
                DatePicker("Day", selection: $date, displayedComponents: .date)
                    .labelsHidden()
                Button("Go to \(model.title(of: DayID.string(from: date)))") {
                    model.show(DayID.string(from: date))
                    close()
                }
                .lineLimit(1)
                .minimumScaleFactor(0.7)
                .controlSize(.small)
            }
            .navigationTitle("Go to a Day")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}
