import SwiftUI

@main
struct SpikeApp: App {
    @State private var text = "none"
    var body: some Scene { WindowGroup { Text(text) } }
}
