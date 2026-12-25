import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// The routine: time pre-logged on the days it comes back on. A tap edits one, and a swipe pauses or resumes it.
struct RoutineScreen: View {
    @Bindable var model: AppModel
    /// The id of the template just added, whose editor opens.
    @State private var added: String?

    var body: some View {
        let categories = Dictionary(
            model.settings.categories.map { ($0.id, $0) }, uniquingKeysWith: { first, _ in first })
        List {
            ForEach(model.settings.templates) { template in
                NavigationLink {
                    TemplateScreen(model: model, id: template.id)
                } label: {
                    row(template, categories: categories)
                }
                .swipeActions(edge: .trailing) {
                    let isOn = template.isEnabled
                    Button(isOn ? "Pause" : "Resume", systemImage: isOn ? "pause.fill" : "play.fill") {
                        if let index = model.settings.templates.firstIndex(where: { $0.id == template.id }) {
                            model.settings.templates[index].isEnabled.toggle()
                        }
                    }
                }
            }
            Button("Add to Routine", systemImage: "plus") { added = model.addTemplate() }
        }
        .navigationTitle("Routine")
        .navigationDestination(isPresented: Binding { added != nil } set: { if !$0 { added = nil } }) {
            if let added { TemplateScreen(model: model, id: added) }
        }
    }

    private func row(_ template: Template, categories: [String: BlockCategory]) -> some View {
        let category = categories[template.categoryID]
        return HStack {
            Image(systemName: category?.symbol ?? "questionmark")
                .foregroundStyle(category.map { Color(rgb: $0.color) } ?? .secondary)
                .frame(width: 22)
            VStack(alignment: .leading, spacing: 1) {
                HStack(spacing: 4) {
                    Text(category?.name ?? "Unknown activity")
                    if template.notifies {
                        Image(systemName: "bell.fill")
                            .font(.caption2)
                            .foregroundStyle(.secondary)
                            .accessibilityLabel("Notifies when it starts")
                    }
                }
                Text(RoutineText.subtitle(
                    of: template, categories: categories, today: model.dayLog, schedule: model.schedule))
                    .font(.footnote.monospacedDigit())
                    .foregroundStyle(.secondary)
            }
        }
        .opacity(template.isEnabled ? 1 : 0.5)
        .accessibilityElement(children: .combine)
    }
}

/// Edits a template: its activity, start, length, days, whether it notifies, and whether it's on.
private struct TemplateScreen: View {
    @Bindable var model: AppModel
    let id: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        // Gone once it's removed, while its screen closes.
        if let template = model.settings.templates.first(where: { $0.id == id }) {
            let binding = binding(for: template)
            Form {
                Toggle("On", isOn: binding.isEnabled)
                activityLink("Activity", current: template.categoryID) { binding.wrappedValue.categoryID = $0 }
                Section("Starts") {
                    Picker("Starts", selection: anchor(of: binding)) {
                        Text("At").tag(Template.Anchor.clock)
                        Text("After Waking").tag(Template.Anchor.wake)
                        Text("Before Bed").tag(Template.Anchor.bed)
                        Text("After Activity").tag(Template.Anchor.after)
                    }
                    if template.anchor == .after {
                        activityLink("After Activity", current: template.afterCategoryID) {
                            binding.wrappedValue.anchor(to: .after, after: $0, in: model.schedule)
                        }
                    }
                    if template.anchor == .clock {
                        WheelsRow("At", time: binding.startMinute)
                    } else {
                        // Up to a whole day.
                        WheelsRow("Starts", length: binding.offset, range: 0...(24 * 60 - Schedule.blockMinutes))
                    }
                }
                Section {
                    // A block to 12 hours.
                    WheelsRow(
                        "Length",
                        length: Binding { template.length * Schedule.blockMinutes } set: {
                            binding.wrappedValue.length = $0 / Schedule.blockMinutes
                        },
                        range: Schedule.blockMinutes...(12 * 60))
                    NavigationLink {
                        WeekdaysScreen(weekdays: binding.weekdays)
                    } label: {
                        ValueLabel("Repeats", value: RoutineText.days(template.weekdays))
                    }
                    Toggle("Notify", isOn: binding.notifies)
                }
                Button("Remove", role: .destructive) {
                    dismiss()
                    model.settings.templates.removeAll { $0.id == id }
                }
            }
            .navigationTitle("Routine")
        }
    }

    private func activityLink(_ title: String, current id: String?, choose: @escaping (String) -> Void) -> some View {
        NavigationLink {
            ActivityChoice(model: model, current: id, choose: choose)
        } label: {
            ValueLabel(title, value: model.settings.categories.first { $0.id == id }?.name ?? "Choose Activity")
        }
    }

    private func binding(for template: Template) -> Binding<Template> {
        Binding {
            model.settings.templates.first { $0.id == id } ?? template
        } set: { changed in
            guard let index = model.settings.templates.firstIndex(where: { $0.id == id }) else { return }
            model.settings.templates[index] = changed
        }
    }

    private func anchor(of template: Binding<Template>) -> Binding<Template.Anchor> {
        Binding { template.wrappedValue.anchor } set: {
            let current = template.wrappedValue
            template.wrappedValue.anchor(
                to: $0, after: current.afterCategoryID, in: model.schedule,
                following: model.dayLog.ends(of: current).first)
        }
    }
}

/// The activities, to pick one for a routine.
private struct ActivityChoice: View {
    let model: AppModel
    let current: String?
    let choose: (String) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        // Whatever view the day is in, a routine is an activity; drawn calm, like the settings around it.
        let snapshot = model.settings.snapshot(at: .now, log: model.dayLog, track: .activity)
        WatchActivityList(
            snapshot: snapshot, theme: MoodTheme(mood: .calm, colorScheme: .dark),
            marked: Set([current].compactMap { $0 }), toggleFavorite: model.toggleFavorite
        ) { id in
            choose(id)
            dismiss()
        } header: {}
        .navigationTitle("Activity")
    }
}

/// The days a routine comes back on.
private struct WeekdaysScreen: View {
    @Binding var weekdays: Set<Int>

    var body: some View {
        List(RoutineText.orderedWeekdays(), id: \.self) { weekday in
            Toggle(Calendar.current.weekdaySymbols[weekday - 1], isOn: Binding { weekdays.contains(weekday) } set: {
                if $0 { weekdays.insert(weekday) } else { weekdays.remove(weekday) }
            })
        }
        .navigationTitle("Repeats")
    }
}
