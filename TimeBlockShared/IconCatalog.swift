import SwiftUI
import TimeBlockKit

/// The icons the built-in activities use, searchable by the icon's own name ("fork.knife") or by the activities
/// that use it ("lunch", "meal"). Any other SF Symbol can be typed by its exact name.
enum IconCatalog {
    /// Each icon once, with the first activity that uses it, which says what it is, and the words it can be found by.
    private static let icons: [(symbol: String, name: String, words: Set<String>)] = {
        var icons: [(symbol: String, name: String, words: Set<String>)] = []
        for category in BlockCategory.defaults {
            let terms = [category.symbol, category.name] + category.keywords
            let words = terms.flatMap { fold($0).split { !$0.isLetter && !$0.isNumber }.map(String.init) }
            if let index = icons.firstIndex(where: { $0.symbol == category.symbol }) {
                icons[index].words.formUnion(words)
            } else {
                icons.append((category.symbol, category.name, Set(words)))
            }
        }
        return icons
    }()

    /// Icons with a word starting with every word of `query`, plus the SF Symbol named exactly `query`.
    static func results(for query: String) -> [String] {
        let query = fold(query).trimmingCharacters(in: .whitespaces)
        guard !query.isEmpty else { return icons.map(\.symbol) }
        let tokens = query.split { !$0.isLetter && !$0.isNumber }.map(String.init)
        var found = icons.filter { icon in
            tokens.allSatisfy { token in icon.words.contains { $0.hasPrefix(token) } }
        }.map(\.symbol)
        if !found.contains(query), symbolExists(query) {
            found.insert(query, at: 0)
        }
        return found
    }

    /// What `symbol` is said to be: the first activity that uses it, or its own name.
    static func name(of symbol: String) -> String {
        icons.first { $0.symbol == symbol }?.name ?? symbol
    }

    private static func fold(_ text: String) -> String {
        text.folding(options: [.caseInsensitive, .diacriticInsensitive], locale: nil)
    }
}

/// Whether there's an SF Symbol named `name`.
func symbolExists(_ name: String) -> Bool {
    #if os(macOS)
    NSImage(systemSymbolName: name, accessibilityDescription: nil) != nil
    #else
    UIImage(systemName: name) != nil
    #endif
}
