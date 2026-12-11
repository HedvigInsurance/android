import Authlib
import DataImportantMessages
import Foundation
import HedvigShared
import IosDataBridge

/// Swift export version of Ugglan's `kotlinRead` (GraphQLError+ReadFailure.swift). The read is a plain Swift `async throws`
/// call now, and a failed read arrives as the Kotlin `ReadFailure` itself, so no NSError userInfo lookup is needed.
nonisolated(nonsending) public func kotlinRead<Output>(
    _ read: () async throws -> Output
) async throws -> Output {
    do {
        return try await read()
    } catch let error as CancellationError {
        throw error
    } catch let failure as ReadFailure {
        if let message = failure.memberFacingMessage {
            throw MemberFacingError(message: message)
        }
        throw GraphQLErrorStandIn(readFailureKind: failure.kind)
    } catch {
        throw GraphQLErrorStandIn.otherError(error: error)
    }
}

public struct MemberFacingError: LocalizedError {
    public let message: String
    public var errorDescription: String? { message }
}

/// Stands in for `hGraphQL.GraphQLError`, which this package cannot import.
public enum GraphQLErrorStandIn: Error {
    case otherError(error: Error)
    case graphQLError

    init(readFailureKind kind: ReadFailureKind) {
        switch kind {
        case .NETWORK: self = .otherError(error: URLError(.notConnectedToInternet))
        case .UNAUTHENTICATED, .OTHER: self = .graphQLError
        }
    }
}

/// How a `<Feature>ClientOctopus` reads through the holder.
public func publicImportantMessages(graph: IosGraphHolder) async throws -> [PublicImportantMessageItem] {
    try await kotlinRead { try await graph.publicImportantMessagesService().messages() }
}
