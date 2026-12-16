package com.hedvig.android.network.clients.apollo

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.apollographql.apollo.annotations.ApolloInternal
import com.apollographql.apollo.api.http.HttpMethod
import com.apollographql.apollo.api.http.HttpRequest
import com.apollographql.apollo.api.http.HttpResponse
import com.apollographql.apollo.api.json.jsonReader
import com.apollographql.apollo.api.json.readAny
import com.apollographql.apollo.network.http.HttpInterceptorChain
import com.hedvig.android.language.Language
import kotlinx.coroutines.test.runTest
import okio.Buffer
import org.junit.Test

@OptIn(ApolloInternal::class)
internal class PendingAccidentDiscountInterceptorTest {
  @Test
  fun `the recommended accident offer becomes 25 percent for 6 months with the new code`() = runTest {
    val response = intercept(
      language = Language.SV_SE,
      body = """
        {"data":{"currentMember":{"crossSellV2":{"recommendedCrossSell":{
          "crossSell":{"id":"crossSell:ACCIDENT","description":"Olycksfall","storeUrl":"$STORE?type=ACCIDENT&code=accident50app"},
          "bannerText":"50% rabatt första året","discountText":"-50%","buttonDescription":"Begränsat erbjudande"
        }}}}}
      """,
    )

    assertThat(response).isEqualTo(
      json(
        """
        {"data":{"currentMember":{"crossSellV2":{"recommendedCrossSell":{
          "crossSell":{"id":"crossSell:ACCIDENT","description":"Olycksfall","storeUrl":"$STORE?type=ACCIDENT&code=accident25app"},
          "bannerText":"25% rabatt i 6 månader","discountText":"-25%","buttonDescription":"Begränsat erbjudande"
        }}}}}
        """,
      ),
    )
  }

  @Test
  fun `the accident row among the other cross-sells gets the 6 month description and leaves the others alone`() =
    runTest {
      val response = intercept(
        language = Language.EN_SE,
        body = """
          {"data":{"currentMember":{"crossSellV2":{"otherCrossSells":[
            {"id":"crossSell:ACCIDENT","description":"50% off your first year","storeUrl":"$STORE?type=ACCIDENT&code=accident50app"},
            {"id":"crossSell:PET","description":"Bundle and save 10%","storeUrl":"$STORE?type=PET&code=bundle"}
          ]}}}}
        """,
      )

      assertThat(response).isEqualTo(
        json(
          """
          {"data":{"currentMember":{"crossSellV2":{"otherCrossSells":[
            {"id":"crossSell:ACCIDENT","description":"25% off for 6 months","storeUrl":"$STORE?type=ACCIDENT&code=accident25app"},
            {"id":"crossSell:PET","description":"Bundle and save 10%","storeUrl":"$STORE?type=PET&code=bundle"}
          ]}}}}
          """,
        ),
      )
    }

  @Test
  fun `a response without the app's accident code is passed on unchanged`() = runTest {
    val body = """{"data":{"currentMember":{"crossSellV2":{"otherCrossSells":[{"id":"crossSell:ACCIDENT",""" +
      """"description":"Accident insurance","storeUrl":"$STORE?type=ACCIDENT"}]}}}}"""

    val interceptor = PendingAccidentDiscountInterceptor { Language.EN_SE }
    val response = interceptor.intercept(request, chainAnswering(body))

    assertThat(response.body!!.readUtf8()).isEqualTo(body)
  }

  private suspend fun intercept(language: Language, body: String): Any? {
    val interceptor = PendingAccidentDiscountInterceptor { language }
    val response = interceptor.intercept(request, chainAnswering(body.trimIndent()))
    return json(response.body!!.readUtf8())
  }

  private fun chainAnswering(body: String) = object : HttpInterceptorChain {
    override suspend fun proceed(request: HttpRequest): HttpResponse =
      HttpResponse.Builder(200).body(Buffer().writeUtf8(body)).build()
  }

  private fun json(text: String): Any? = Buffer().writeUtf8(text.trimIndent()).jsonReader().readAny()

  private val request = HttpRequest.Builder(HttpMethod.Post, "https://octopus.test/graphql").build()

  private companion object {
    const val STORE = "https://www.dev.hedvigit.com/api/redirect/recommend"
  }
}
