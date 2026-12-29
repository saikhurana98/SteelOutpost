#if SIDELOAD_UPDATES
import CryptoKit
import Foundation
import WebKit

/// Each process plays one immutable snapshot. An unconfirmed launch is rolled
/// back on the next start, even when the device has no network connection.
final class GameUpdates: NSObject, WKScriptMessageHandler {
    private struct Envelope: Decodable { let body, signature: Data }
    private struct Release: Decodable {
        let format, revision: Int
        let version: String
        let web: Data
    }
    private struct Snapshot: Codable { let manifest, game: Data }

    private static let publicKey = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEl+Ww2aFIx7lRHHiN3l46PN+SdlIlZrcTiuMNjQ+zqyriCOPmnvMFmT4Yg02Wc9EC+z3Sr+RO6xqCyGJ+dOjJIQ=="
    private static let origin = "https://github.com/saikhurana98/SteelOutpost/releases/"
    private static let folder = URL.applicationSupportDirectory.appending(path: "GameUpdates")
    private static let defaults = UserDefaults.standard
    private static let builtIn = Int(Bundle.main.infoDictionary!["CFBundleVersion"] as! String)!
    static let shared = GameUpdates()
    private var trial: Int?
    private(set) var files: [String: Data]?

    private static func verified(_ bytes: Data) throws -> Release {
        let envelope = try JSONDecoder().decode(Envelope.self, from: bytes)
        let key = try P256.Signing.PublicKey(derRepresentation: Data(base64Encoded: publicKey)!)
        let signature = try P256.Signing.ECDSASignature(derRepresentation: envelope.signature)
        guard key.isValidSignature(signature, for: envelope.body) else { throw URLError(.cannotDecodeContentData) }
        let release = try JSONDecoder().decode(Release.self, from: envelope.body)
        guard release.format == 1, release.revision > builtIn,
              release.version.range(of: #"^[0-9]+\.[0-9]+\.[0-9]+$"#, options: .regularExpression) != nil else {
            throw URLError(.unsupportedURL)
        }
        return release
    }

    private static func decode(_ snapshot: Snapshot, revision: Int) throws -> [String: Data] {
        let release = try verified(snapshot.manifest)
        guard release.revision == revision, Data(SHA256.hash(data: snapshot.game)) == release.web else {
            throw URLError(.cannotDecodeContentData)
        }
        let files = try JSONDecoder().decode([String: Data].self, from: snapshot.game)
        for name in ["index.html","game.js","classes.wasm","rooms.js","network.js","protobuf.min.js","relay.proto"] {
            guard files[name]?.isEmpty == false else { throw URLError(.fileDoesNotExist) }
        }
        return files
    }

    private static func path(_ revision: Int) -> URL { folder.appending(path: "\(revision).plist") }

    private static func fetch(_ suffix: String, limit: Int) async throws -> Data {
        let request = URLRequest(url: URL(string: origin + suffix)!, cachePolicy: .reloadIgnoringLocalCacheData,
                                 timeoutInterval: 30)
        let (file, response) = try await URLSession.shared.download(for: request)
        defer { try? FileManager.default.removeItem(at: file) }
        guard (response as? HTTPURLResponse)?.statusCode == 200, response.url?.scheme == "https",
              let size = try file.resourceValues(forKeys: [.fileSizeKey]).fileSize, size <= limit else {
            throw URLError(.badServerResponse)
        }
        return try Data(contentsOf: file)
    }

    private static func check(after revision: Int) async throws {
        let manifest = try await fetch("latest/download/mobile.json", limit: 4096)
        let release = try verified(manifest)
        guard release.revision > revision else { return }
        let game = try await fetch("download/v\(release.version)/game.json", limit: 12 * 1024 * 1024)
        let snapshot = Snapshot(manifest: manifest, game: game)
        _ = try decode(snapshot, revision: release.revision)
        var dir = folder
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try dir.setResourceValues(values)
        try PropertyListEncoder().encode(snapshot).write(to: path(release.revision), options: .atomic)
        defaults.set(release.revision, forKey: "pendingGame")
    }

    private override init() {
        super.init()
        let defaults = Self.defaults
        let pending = defaults.integer(forKey: "pendingGame")
        let active = defaults.integer(forKey: "activeGame")
        var floor = max(Self.builtIn, active, defaults.integer(forKey: "failedGame"))
        // Consume the pending slot before WebKit starts. Only a healthy boot promotes it.
        defaults.removeObject(forKey: "pendingGame")
        for revision in [pending, active] where revision > Self.builtIn {
            if revision == pending && revision <= floor { continue }
            guard let bytes = try? Data(contentsOf: Self.path(revision)),
                  let snapshot = try? PropertyListDecoder().decode(Snapshot.self, from: bytes),
                  let game = try? Self.decode(snapshot, revision: revision) else { continue }
            files = game
            if revision == pending {
                trial = revision
                defaults.set(revision, forKey: "failedGame")
                floor = revision
            }
            break
        }
        let minimum = floor
        Task.detached(priority: .utility) { try? await Self.check(after: minimum) }
    }

    func confirmBoot(in controller: WKUserContentController) {
        guard trial != nil else { return }
        controller.add(self, name: "outpostReady")
        let script = """
        const checkBoot = setInterval(() => {
          if (document.querySelector('#status')?.hidden) {
            clearInterval(checkBoot);
            window.webkit.messageHandlers.outpostReady.postMessage(true);
          }
        }, 500);
        """
        controller.addUserScript(WKUserScript(source: script, injectionTime: .atDocumentEnd, forMainFrameOnly: true))
    }

    func userContentController(_ controller: WKUserContentController, didReceive message: WKScriptMessage) {
        guard message.frameInfo.isMainFrame, message.frameInfo.request.url?.scheme == "outpost",
              let revision = trial else { return }
        trial = nil
        Self.defaults.set(revision, forKey: "activeGame")
        Self.defaults.removeObject(forKey: "failedGame")
        for file in (try? FileManager.default.contentsOfDirectory(at: Self.folder, includingPropertiesForKeys: nil)) ?? [] {
            if let old = Int(file.deletingPathExtension().lastPathComponent), old < revision {
                try? FileManager.default.removeItem(at: file)
            }
        }
    }
}
#endif
