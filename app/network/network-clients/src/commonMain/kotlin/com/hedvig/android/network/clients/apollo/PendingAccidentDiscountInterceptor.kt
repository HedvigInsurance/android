package com.hedvig.android.network.clients.apollo

import com.apollographql.apollo.annotations.ApolloInternal
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.api.json.buildJsonString
import com.apollographql.apollo.api.json.jsonReader
import com.apollographql.apollo.api.json.readAny
import com.apollographql.apollo.api.json.writeAny
import com.apollographql.apollo.network.http.HttpInterceptor
import com.apollographql.apollo.network.http.HttpInterceptorChain
import com.hedvig.android.language.Language
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8

/**
 * LOCAL ONLY, never to be merged. Answers as storefront's unmerged `feat/accident-discount-25-for-6-months` branch
 * would, so the app's surfaces can be checked before that backend change is deployed.
 *
 * Wherever today's backend hands out the app's accident discount (a store URL carrying `code=accident50app`), the
 * code becomes `accident25app`, the recommendation card reads 25% for 6 months, and the accident row among the other
 * cross-sells gets the 6 month description. The texts are the proposed copy for the two new Lokalise keys.
 */
internal class PendingAccidentDiscountInterceptor(
  private val language: () -> Language,
) : HttpInterceptor {
  override suspend fun intercept(request: HttpRequest, chain: HttpInterceptorChain): HttpResponse {
    val response = chain.proceed(request)
    val bytes = response.body?.readByteString() ?: return response
    val rewritten = if (bytes.utf8().contains(OLD_CODE, ignoreCase = true)) rewrite(bytes) else bytes
    return HttpResponse.Builder(response.statusCode)
      .headers(response.headers.filterNot { it.name.equals("Content-Length", ignoreCase = true) })
      .addExecutionContext(response.executionContext)
      .body(Buffer().write(rewritten))
      .build()
  }

  @OptIn(ApolloInternal::class)
  private fun rewrite(bytes: ByteString): ByteString {
    val json = Buffer().write(bytes).jsonReader().readAny()
    val rewritten = rewriteNode(json, parentKey = null, texts = texts(language()))
    return buildJsonString { writeAny(rewritten) }.encodeUtf8()
  }

  private fun rewriteNode(node: Any?, parentKey: String?, texts: Texts): Any? = when (node) {
    is Map<*, *> -> rewriteObject(node, parentKey, texts)
    is List<*> -> node.map { rewriteNode(it, parentKey, texts) }
    else -> node
  }

  private fun rewriteObject(node: Map<*, *>, parentKey: String?, texts: Texts): Map<String, Any?> {
    val result = node.entries.associate { (key, value) -> key as String to rewriteNode(value, key, texts) }
      .toMutableMap()
    val storeUrl = node["storeUrl"] as? String
    if (storeUrl != null && storeUrl.contains(OLD_CODE, ignoreCase = true)) {
      result["storeUrl"] = storeUrl.replace(OLD_CODE, NEW_CODE, ignoreCase = true)
      if (parentKey == "otherCrossSells" && "description" in result) result["description"] = texts.listDescription
    }
    val recommended = node["crossSell"] as? Map<*, *>
    if ((recommended?.get("storeUrl") as? String)?.contains(OLD_CODE, ignoreCase = true) == true) {
      if ("bannerText" in result) result["bannerText"] = texts.bannerText
      if ("discountText" in result) result["discountText"] = "-25%"
    }
    return result
  }

  private class Texts(val bannerText: String, val listDescription: String)

  private fun texts(language: Language): Texts = when (language) {
    Language.SV_SE -> Texts(bannerText = "25% rabatt i 6 månader", listDescription = "25% rabatt i 6 månader")
    Language.EN_SE -> Texts(bannerText = "25% off for 6 months", listDescription = "25% off for 6 months")
  }

  private companion object {
    const val OLD_CODE = "accident50app"
    const val NEW_CODE = "accident25app"
  }
}
