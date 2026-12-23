import CryptoKit
import Foundation
import Security
import Shared

private let encryptedPrefix = "enc:v1:"

final class KeychainCredentialCipher: NSObject, CredentialCipher {
    private lazy var key = storedKey() ?? newKey()

    func encrypt(secret: SecretText) -> String {
        do {
            let sealed = try AES.GCM.seal(Data(secret.value.utf8), using: key)
            guard let combined = sealed.combined else { fatalError("AES-GCM returned no combined box") }
            return encryptedPrefix + combined.base64EncodedString()
        } catch {
            fatalError("Could not encrypt a credential: \(error)")
        }
    }

    func decrypt(stored: String) -> SecretText {
        guard stored.hasPrefix(encryptedPrefix) else { return SecretText(value: stored) }
        let payload = Data(base64Encoded: String(stored.dropFirst(encryptedPrefix.count)))
        guard
            let payload,
            let box = try? AES.GCM.SealedBox(combined: payload),
            let plain = try? AES.GCM.open(box, using: key)
        else {
            NSLog("A saved password could not be decrypted with this install's key")
            return SecretText(value: "")
        }
        return SecretText(value: String(decoding: plain, as: UTF8.self))
    }

    private var query: [CFString: Any] {
        [
            kSecClass: kSecClassGenericPassword,
            kSecAttrService: "com.bespectacledcyborg.remoteexplorer",
            kSecAttrAccount: "remote_explorer_credentials",
        ]
    }

    private func storedKey() -> SymmetricKey? {
        var found: CFTypeRef?
        let request = query.merging([kSecReturnData: true]) { _, new in new }
        guard SecItemCopyMatching(request as CFDictionary, &found) == errSecSuccess else { return nil }
        return (found as? Data).map { SymmetricKey(data: $0) }
    }

    private func newKey() -> SymmetricKey {
        let key = SymmetricKey(size: .bits256)
        let item = query.merging([
            kSecValueData: key.withUnsafeBytes { Data($0) },
            kSecAttrAccessible: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        ]) { _, new in new }
        let status = SecItemAdd(item as CFDictionary, nil)
        guard status == errSecSuccess else { fatalError("Could not save the credential key: \(status)") }
        return key
    }
}
