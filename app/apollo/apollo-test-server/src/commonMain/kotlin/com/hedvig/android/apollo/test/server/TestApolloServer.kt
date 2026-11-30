package com.hedvig.android.apollo.test.server

import com.apollographql.apollo.ApolloClient
import com.apollographql.ktor.ktorClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch

/**
 * A backend for an Apollo client in `commonTest`, on the JVM and on iOS. Answers each request with the JSON
 * [nextResponse] returns, or with HTTP 500 when it returns null, and counts the requests.
 */
@OptIn(ExperimentalAtomicApi::class)
class TestApolloServer(private val nextResponse: suspend () -> String?) {
  private val requestCount = AtomicInt(0)

  val requests: Int
    get() = requestCount.load()

  /**
   * A client sending to this server. [configure] adds what the module's own generated code provides, such as the
   * normalized cache: `apolloClient { with(Cache) { cache(MemoryCacheFactory()) } }`.
   */
  fun apolloClient(configure: ApolloClient.Builder.() -> ApolloClient.Builder = { this }): ApolloClient =
    ApolloClient.Builder()
      .serverUrl("https://example.test/graphql")
      .ktorClient(
        HttpClient(
          MockEngine {
            requestCount.incrementAndFetch()
            val json = nextResponse()
            respond(
              content = json ?: "",
              status = if (json == null) HttpStatusCode.InternalServerError else HttpStatusCode.OK,
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
          },
        ),
      )
      .configure()
      .build()
}
