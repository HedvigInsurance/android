package com.hedvig.android.data.importantmessages

import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.memory.MemoryCacheFactory
import com.hedvig.android.apollo.test.server.TestApolloServer
import octopus.cache.Cache

/** Has a normalized cache, as the app's public client does, so a cache read would show as a missing request. */
internal fun TestApolloServer.cachedApolloClient(): ApolloClient = apolloClient {
  with(Cache) { cache(MemoryCacheFactory()) }
}

internal fun messagesJson(vararg messages: String): String =
  """{ "data": { "publicImportantMessages": [ ${messages.joinToString()} ] } }"""

internal fun messageJson(
  id: String,
  message: String = "Message $id",
  severity: String = "INFO",
  linkUrl: String? = null,
  linkButtonText: String = "Open",
): String {
  val linkInfo = if (linkUrl == null) {
    "null"
  } else {
    """{ "__typename": "LinkInfo", "url": "$linkUrl", "buttonText": "$linkButtonText" }"""
  }
  return """
    {
      "__typename": "PublicImportantMessage",
      "id": "$id",
      "message": "$message",
      "severity": "$severity",
      "linkInfo": $linkInfo
    }
    """.trimIndent()
}
