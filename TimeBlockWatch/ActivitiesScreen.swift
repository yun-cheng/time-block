import SwiftUI
import TimeBlockKit
import TimeBlockUI

/// The current view's whole library: groups and their activities, to star, edit, add or remove, and the ones removed,
/// to put back.
struct ActivitiesScreen: View {
    @Bindable var model: AppModel
    @State private var query = ""
    /// The id of the activity or group just added, whose editor opens.
    @State private var added: String?

    var body: some View {
        let track = model.settings.track
        let all = model.settings.categories.filter { $0.track == track && !$0.isRetired }
        let removed = model.settings.categories.filter { $0.track == track && $0.isRemoved }
        List {
            if !query.trimmingCharacters(in: .whitespaces).isEmpty {
                ActivityRows(model: model, categories: Array(ActivitySearch.results(for: query, in: all).prefix(30)))
            } else {
                if track == .activity {
                    ForEach(model.settings.groups) { group in
                        NavigationLink {
                            GroupScreen(model: model, id: group.id)
                        } label: {
                            Label {
                                Text(group.name)
                            } icon: {
                                Circle().fill(Color(rgb: group.color)).frame(width: 12, height: 12)
                            }
                        }
                    }
                    Button("New Group", systemImage: "folder.badge.plus") { added = model.addGroup() }
                } else {
                    ActivityRows(model: model, categories: all)
                    Button("New Activity", systemImage: "plus") { added = model.addActivity(in: track) }
                }
                if !removed.isEmpty {
                    NavigationLink {
                        RemovedScreen(model: model, track: track)
                    } label: {
                        Label("Removed", systemImage: "trash")
                    }
                }
            }
        }
        .searchable(text: $query, prompt: "Search \(all.count) activities")
        .navigationTitle(track == .activity ? "Activities" : "\(track.name) Activities")
        .navigationDestination(isPresented: Binding { added != nil } set: { if !$0 { added = nil } }) {
            if let added {
                if track == .activity {
                    GroupScreen(model: model, id: added)
                } else {
                    ActivityEditor(model: model, id: added)
                }
            }
        }
    }
}

/// Activities, each with its star; a tap on the rest of one edits it.
private struct ActivityRows: View {
    let model: AppModel
    let categories: [BlockCategory]

    var body: some View {
        ForEach(categories) { category in
            let isStarred = model.settings.favorites.contains(category.id)
            HStack {
                NavigationLink {
                    ActivityEditor(model: model, id: category.id)
                } label: {
                    Label {
                        Text(category.name)
                    } icon: {
                        Image(systemName: category.symbol).foregroundStyle(Color(rgb: category.color))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                Button {
                    model.toggleFavorite(category.id)
                } label: {
                    Image(systemName: isStarred ? "star.fill" : "star")
                        .foregroundStyle(isStarred ? Color.yellow : Color.secondary)
                        .frame(width: 34, height: 34)
                        .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel("\(isStarred ? "Unstar" : "Star") \(category.name)")
            }
        }
    }
}

/// A group's activities, and under them its name and color. One of your own can be removed once it's empty.
private struct GroupScreen: View {
    @Bindable var model: AppModel
    let id: String
    @State private var added: String?
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        // Gone once it's removed, while its screen closes.
        if let group = model.settings.groups.first(where: { $0.id == id }) {
            let members = model.settings.categories.filter { $0.group?.id == id && !$0.isRetired }
            List {
                ActivityRows(model: model, categories: members)
                Button("New Activity", systemImage: "plus") { added = model.addActivity(in: .activity, group: group) }
                Section("Edit Group") {
                    NameField(title: "Group name", name: group.name) { name in
                        var group = group
                        group.name = name
                        model.settings.save(group)
                    }
                    ColorLink(color: group.color) { color in
                        var group = group
                        group.color = color
                        model.settings.save(group)
                    }
                    if model.settings.isEdited(group) {
                        Button("Reset") { model.settings.reset(group) }
                    }
                    if !group.isBuiltIn && members.isEmpty {
                        Button("Remove Group", role: .destructive) {
                            dismiss()
                            model.removeGroup(id)
                        }
                    }
                }
            }
            .navigationTitle(group.name)
            .navigationDestination(isPresented: Binding { added != nil } set: { if !$0 { added = nil } }) {
                if let added { ActivityEditor(model: model, id: added) }
            }
        }
    }
}

/// Edits the name, group and icon of an activity (the color, for a posture). A built-in one can go back to how it came.
private struct ActivityEditor: View {
    @Bindable var model: AppModel
    let id: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        if let category = model.settings.categories.first(where: { $0.id == id }) {
            let edit = { (change: (inout BlockCategory) -> Void) in
                var category = category
                change(&category)
                model.settings.save(category)
            }
            Form {
                NameField(title: "Name", name: category.name) { name in edit { $0.name = name } }
                if category.group != nil {
                    Picker("Group", selection: Binding { category.group?.id ?? CategoryGroup.life.id } set: { id in
                        edit { $0.group = model.settings.groups.first { $0.id == id } }
                    }) {
                        ForEach(model.settings.groups) { Text($0.name).tag($0.id) }
                    }
                } else {
                    ColorLink(color: category.color) { color in edit { $0.color = color } }
                }
                NavigationLink {
                    IconScreen(selected: category.symbol, color: Color(rgb: category.color)) { symbol in
                        edit { $0.symbol = symbol }
                    }
                } label: {
                    Label {
                        Text("Choose Icon")
                    } icon: {
                        Image(systemName: category.symbol).foregroundStyle(Color(rgb: category.color))
                    }
                }
                if model.settings.isEdited(category) {
                    Button("Reset") { model.settings.reset(category) }
                }
                Button("Remove", role: .destructive) {
                    dismiss()
                    model.removeActivity(id)
                }
            }
            .navigationTitle(category.name)
        }
    }
}

/// A name to type or dictate. Left empty, it goes back to what it was.
private struct NameField: View {
    let title: String
    let name: String
    let save: (String) -> Void
    @State private var text: String

    init(title: String, name: String, save: @escaping (String) -> Void) {
        self.title = title
        self.name = name
        self.save = save
        _text = State(initialValue: name)
    }

    var body: some View {
        TextField(title, text: $text)
            .onSubmit {
                if text.trimmingCharacters(in: .whitespaces).isEmpty { text = name } else if text != name { save(text) }
            }
            // Reset puts the built-in one back.
            .onChange(of: name) { text = name }
    }
}

/// The colors to pick from: the groups' own, as there's no color picker on the watch.
private struct ColorLink: View {
    let color: RGB
    let choose: (RGB) -> Void

    var body: some View {
        NavigationLink {
            ColorScreen(color: color, choose: choose)
        } label: {
            Label {
                Text("Color")
            } icon: {
                Circle().fill(Color(rgb: color)).frame(width: 16, height: 16)
            }
        }
    }
}

private struct ColorScreen: View {
    let color: RGB
    let choose: (RGB) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let colors = CategoryGroup.builtIn.map(\.color) + CategoryGroup.ownColors
        ScrollView {
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 38))], spacing: 8) {
                ForEach(Array(colors.enumerated()), id: \.offset) { index, option in
                    Button {
                        choose(option)
                        dismiss()
                    } label: {
                        Circle()
                            .fill(Color(rgb: option))
                            .frame(width: 34, height: 34)
                            .overlay { if option == color { Circle().strokeBorder(.white, lineWidth: 3) } }
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Color \(index + 1)")
                    .accessibilityAddTraits(option == color ? .isSelected : [])
                }
            }
        }
        .navigationTitle("Color")
    }
}

/// The icons to pick from, searched as `IconCatalog` finds them.
private struct IconScreen: View {
    let selected: String
    let color: Color
    let choose: (String) -> Void
    @State private var query = ""
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let icons = IconCatalog.results(for: query)
        ScrollView {
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 36))], spacing: 6) {
                ForEach(icons, id: \.self) { symbol in
                    let isSelected = symbol == selected
                    Button {
                        choose(symbol)
                        dismiss()
                    } label: {
                        Image(systemName: symbol)
                            .font(.system(size: 16))
                            .frame(width: 36, height: 34)
                            .foregroundStyle(isSelected ? Color.white : color)
                            .background(
                                RoundedRectangle(cornerRadius: 8).fill(isSelected ? color : .white.opacity(0.08)))
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(IconCatalog.name(of: symbol))
                    .accessibilityAddTraits(isSelected ? .isSelected : [])
                }
            }
            if icons.isEmpty {
                Text("No icon named “\(query)”").foregroundStyle(.secondary)
            }
        }
        .searchable(text: $query, prompt: "Search icons")
        .navigationTitle("Choose Icon")
    }
}

/// The activities removed, each with a way back.
private struct RemovedScreen: View {
    @Bindable var model: AppModel
    let track: Track

    var body: some View {
        List(model.settings.categories.filter { $0.track == track && $0.isRemoved }) { category in
            HStack {
                Label {
                    Text(category.name).foregroundStyle(.secondary)
                } icon: {
                    Image(systemName: category.symbol).foregroundStyle(Color(rgb: category.color))
                }
                Spacer(minLength: 4)
                Button("Put Back") { model.settings.restore(category.id) }
                    .buttonStyle(.borderless)
                    .font(.footnote)
            }
        }
        .navigationTitle("Removed")
    }
}
