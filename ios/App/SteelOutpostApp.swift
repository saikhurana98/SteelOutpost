import SwiftUI
import WebKit

@main
struct SteelOutpostApp: App {
    var body: some Scene {
        WindowGroup {
            Battlefield()
                .background(Color.black)
                .ignoresSafeArea()
                .statusBarHidden()
                .persistentSystemOverlays(.hidden)
        }
    }
}

struct Battlefield: UIViewRepresentable {
    func makeUIView(context: Context) -> WKWebView {
        let view = BundleServer.makeView(root: Bundle.main.resourceURL!.appendingPathComponent("web"))
        view.scrollView.isScrollEnabled = false
        view.scrollView.contentInsetAdjustmentBehavior = .never
        view.scrollView.bounces = false
        view.isOpaque = false
        view.backgroundColor = .black
        view.navigationDelegate = context.coordinator
        return view
    }
    func updateUIView(_ view: WKWebView, context: Context) {}
    func makeCoordinator() -> Coordinator { Coordinator() }

    final class Coordinator: NSObject, WKNavigationDelegate {
        func webViewWebContentProcessDidTerminate(_ webView: WKWebView) { webView.reload() }
    }
}
