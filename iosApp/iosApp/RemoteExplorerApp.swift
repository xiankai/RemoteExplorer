import Shared
import SwiftUI

@main
struct RemoteExplorerApp: App {
    var body: some Scene {
        WindowGroup {
            SharedInterface().ignoresSafeArea()
        }
    }
}

private struct SharedInterface: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.mainViewController(
            connector: AmsmbConnector(),
            credentialCipher: KeychainCredentialCipher(),
            version: Bundle.main.appVersion
        )
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

private extension Bundle {
    var appVersion: AppVersion {
        AppVersion(
            name: infoText("CFBundleShortVersionString"),
            commitSha: infoText("CommitSha"),
            buildType: infoText("BuildType")
        )
    }

    func infoText(_ key: String) -> String {
        object(forInfoDictionaryKey: key) as? String ?? "unknown"
    }
}
