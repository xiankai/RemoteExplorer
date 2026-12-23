import AMSMB2
import Foundation
import Shared

final class AmsmbConnector: NSObject, SmbConnector {
    func connect(login: SmbLogin) -> SmbReply {
        var address = URLComponents()
        address.scheme = "smb"
        address.host = login.hostname
        address.port = Int(login.port)
        let credential = URLCredential(user: login.username, password: login.password, persistence: .none)
        guard
            let url = address.url,
            let manager = SMB2Manager(url: url, domain: login.domain, credential: credential)
        else {
            return .failed(.other, "\(login.hostname) is not a valid server name")
        }
        return waitFor { done in
            manager.connectShare(name: login.shareName) { error in
                done(error.map(SmbReply.failed) ?? .of(share: AmsmbShare(manager)))
            }
        }
    }
}

private final class AmsmbShare: NSObject, SmbShare {
    private let manager: SMB2Manager

    init(_ manager: SMB2Manager) {
        self.manager = manager
    }

    func list(path: String) -> SmbReply {
        waitFor { done in
            manager.contentsOfDirectory(atPath: path) { result in
                done(result.reply { .of(entries: $0.map(SmbEntry.init(attributes:))) })
            }
        }
    }

    func entry(path: String) -> SmbReply {
        waitFor { done in
            manager.attributesOfItem(atPath: path) { result in
                done(result.reply { .of(entries: [SmbEntry(attributes: $0)]) })
            }
        }
    }

    func read(path: String, offset: Int64, length: Int32) -> SmbReply {
        waitFor { done in
            manager.contents(atPath: path, range: offset..<(offset + Int64(length)), progress: nil) { result in
                done(result.reply { .of(data: $0) })
            }
        }
    }

    func createFolder(path: String) -> SmbReply {
        waitFor { done in
            manager.createDirectory(atPath: path) { done($0.map(SmbReply.failed) ?? .done) }
        }
    }

    func move(from: String, to: String) -> SmbReply {
        waitFor { done in
            manager.moveItem(atPath: from, toPath: to) { done($0.map(SmbReply.failed) ?? .done) }
        }
    }
}

private final class ReplyBox: @unchecked Sendable {
    var reply: SmbReply?
}

private func waitFor(_ start: (@escaping @Sendable (SmbReply) -> Void) -> Void) -> SmbReply {
    let box = ReplyBox()
    let finished = DispatchSemaphore(value: 0)
    start { reply in
        box.reply = reply
        finished.signal()
    }
    finished.wait()
    return box.reply ?? .failed(.other, "The share did not answer")
}

private extension Result {
    func reply(_ success: (Success) -> SmbReply) -> SmbReply {
        switch self {
        case .success(let value): success(value)
        case .failure(let error): .failed(error)
        }
    }
}

private extension SmbEntry {
    convenience init(attributes: [URLResourceKey: any Sendable]) {
        let modified = attributes[.contentModificationDateKey] as? Date ?? .distantPast
        self.init(
            name: attributes[.nameKey] as? String ?? "",
            isFolder: (attributes[.isDirectoryKey] as? NSNumber)?.boolValue ?? false,
            size: (attributes[.fileSizeKey] as? NSNumber)?.int64Value ?? 0,
            modifiedAtMillis: Int64(modified.timeIntervalSince1970 * 1000)
        )
    }
}

private extension SmbReply {
    static var done: SmbReply { SmbReply(share: nil, entries: nil, data: nil, failure: nil) }

    static func of(share: SmbShare) -> SmbReply { SmbReply(share: share, entries: nil, data: nil, failure: nil) }

    static func of(entries: [SmbEntry]) -> SmbReply { SmbReply(share: nil, entries: entries, data: nil, failure: nil) }

    static func of(data: Data) -> SmbReply { SmbReply(share: nil, entries: nil, data: data, failure: nil) }

    static func failed(_ kind: SmbFailureKind, _ message: String) -> SmbReply {
        SmbReply(share: nil, entries: nil, data: nil, failure: SmbFailure(kind: kind, message: message))
    }

    static func failed(_ error: any Error) -> SmbReply {
        let kind: SmbFailureKind = switch (error as? POSIXError)?.code {
        case .ENOENT, .ENOTDIR: .notFound
        case .EACCES, .EPERM: .accessDenied
        case .EEXIST: .alreadyExists
        default: .other
        }
        return failed(kind, error.localizedDescription)
    }
}
