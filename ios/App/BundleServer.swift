import Foundation
import WebKit

/// Serve only resources bundled with this app. The campaign and AI simulation
/// work offline. The relay receives multiplayer traffic only.
final class BundleServer: NSObject, WKURLSchemeHandler {
    let root: URL
    private let mime = ["html": "text/html", "js": "text/javascript", "wasm": "application/wasm",
                        "proto": "text/plain", "webp": "image/webp", "wav": "audio/wav"]

    init(root: URL) { self.root = root.standardizedFileURL }

    func webView(_ webView: WKWebView, start task: WKURLSchemeTask) {
        guard let url = task.request.url, url.host == "game" else {
            task.didFailWithError(URLError(.badURL))
            return
        }
        let file = root.appendingPathComponent(url.path).standardizedFileURL
        guard file.path.hasPrefix(root.path + "/"), let type = mime[file.pathExtension],
              let data = try? Data(contentsOf: file, options: .mappedIfSafe) else {
            task.didFailWithError(URLError(.fileDoesNotExist))
            return
        }
        let encoding = ["html", "js", "proto"].contains(file.pathExtension) ? "utf-8" : nil
        task.didReceive(URLResponse(url: url, mimeType: type, expectedContentLength: data.count,
                                    textEncodingName: encoding))
        task.didReceive(data)
        task.didFinish()
    }

    func webView(_ webView: WKWebView, stop task: WKURLSchemeTask) {}

    @MainActor
    static func makeView(root: URL) -> WKWebView {
        let config = WKWebViewConfiguration()
        config.setURLSchemeHandler(BundleServer(root: root), forURLScheme: "outpost")
        let relay = "globalThis.outpostRelay = 'wss://steeloutpost.makesomething.in/ws';"
        config.userContentController.addUserScript(WKUserScript(source: relay,
            injectionTime: .atDocumentStart, forMainFrameOnly: true))
        let view = WKWebView(frame: .zero, configuration: config)
        view.load(URLRequest(url: URL(string: "outpost://game/index.html")!))
        return view
    }
}
