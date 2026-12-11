import HedvigShared
import IosDataBridge

public func failingReadKind() async -> String {
    do {
        _ = try await SwiftExportProbe().failingRead(kind: .UNAUTHENTICATED, memberFacing: false)
        return "no error"
    } catch let failure as ReadFailure {
        return "\(failure.kind)"
    } catch {
        return "\(type(of: error))"
    }
}
