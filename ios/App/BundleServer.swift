import Foundation
import Darwin
import WebKit

/// Use one verified snapshot for all requests, with an offline bundled default.
final class BundleServer: NSObject, WKURLSchemeHandler {
    let root: URL
    private let mime = ["html": "text/html", "js": "text/javascript", "wasm": "application/wasm",
                        "webmanifest": "application/manifest+json", "png": "image/png",
                        "proto": "text/plain", "webp": "image/webp", "wav": "audio/wav"]

    init(root: URL) { self.root = root.standardizedFileURL }

    private func read(_ file: URL) -> Data? {
        #if SIDELOAD_UPDATES
        if let files = GameUpdates.shared.files {
            return files[String(file.path.dropFirst(root.path.count + 1))]
        }
        #endif
        return try? Data(contentsOf: file, options: .mappedIfSafe)
    }

    func webView(_ webView: WKWebView, start task: WKURLSchemeTask) {
        guard let url = task.request.url, url.host == "game" else {
            task.didFailWithError(URLError(.badURL))
            return
        }
        let file = root.appendingPathComponent(url.path).standardizedFileURL
        guard file.path.hasPrefix(root.path + "/"), let type = mime[file.pathExtension],
              let data = read(file) else {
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

    private static func wifiAddress() -> String {
        var head: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&head) == 0, let first = head else { return "" }
        defer { freeifaddrs(first) }
        var item = head
        while let entry = item?.pointee {
            item = entry.ifa_next
            guard String(cString: entry.ifa_name) == "en0", let addr = entry.ifa_addr,
                  addr.pointee.sa_family == AF_INET else { continue }
            var buffer = [CChar](repeating: 0, count: Int(INET_ADDRSTRLEN))
            if getnameinfo(addr, socklen_t(addr.pointee.sa_len), &buffer, socklen_t(buffer.count), nil, 0, NI_NUMERICHOST) == 0 {
                return String(cString: buffer)
            }
        }
        return ""
    }

    @MainActor
    static func makeView(root: URL) -> WKWebView {
        let config = WKWebViewConfiguration()
        #if SIDELOAD_UPDATES
        GameUpdates.shared.confirmBoot(in: config.userContentController)
        #endif
        config.setURLSchemeHandler(BundleServer(root: root), forURLScheme: "outpost")
        let relay = "globalThis.outpostRelay = 'wss://steeloutpost.makesomething.in/ws'; globalThis.outpostIP = '\(wifiAddress())';"
        config.userContentController.addUserScript(WKUserScript(source: relay,
            injectionTime: .atDocumentStart, forMainFrameOnly: true))
        let view = WKWebView(frame: .zero, configuration: config)
        view.load(URLRequest(url: URL(string: "outpost://game/index.html")!))
        return view
    }
}
