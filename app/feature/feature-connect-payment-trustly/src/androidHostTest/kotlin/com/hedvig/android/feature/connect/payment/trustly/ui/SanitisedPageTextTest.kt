package com.hedvig.android.feature.connect.payment.trustly.ui

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import org.junit.Test

class SanitisedPageTextTest {
  @Test
  fun `numbers of four or more digits are masked, also when split by spaces or dashes`() {
    assertThat(sanitisedPageText("Personnummer 19900101-1234", 200)).isEqualTo("Personnummer {n}")
    assertThat(sanitisedPageText("Konto 8327-9, 123 456 789-0", 200)).isEqualTo("Konto {n}, {n}")
    assertThat(sanitisedPageText("Reconnecting in 1000ms", 200)).isEqualTo("Reconnecting in {n}ms")
    assertThat(sanitisedPageText("Steg 2 av 3", 200)).isEqualTo("Steg 2 av 3")
  }

  @Test
  fun `urls keep only scheme, host and a masked path, and other queries are dropped`() {
    assertThat(sanitisedPageText("Opening wss://ws.trustly.com/s/abcdef123456?sessionId=x&token=y now", 200))
      .isEqualTo("Opening wss://ws.trustly.com/s/{id} now")
    assertThat(sanitisedPageText("GET /api/poll?orderId=1&token=y failed", 200))
      .isEqualTo("GET /api/poll?{query} failed")
    assertThat(sanitisedPageText("Sure?", 200)).isEqualTo("Sure?")
  }

  @Test
  fun `emails, id-like tokens and quotes are masked`() {
    assertThat(sanitisedPageText("Sent to anna.svensson@example.se", 200)).isEqualTo("Sent to {email}")
    assertThat(sanitisedPageText("token eyJhbGciOi1JIUzI1NiJ9abc done", 200)).isEqualTo("token {id} done")
    assertThat(sanitisedPageText("Say \"hej\"", 200)).isEqualTo("Say 'hej'")
  }

  @Test
  fun `whitespace collapses, the length is capped, and empty text is none`() {
    assertThat(sanitisedPageText("  Anslut \n\t till   Swedbank ", 200)).isEqualTo("Anslut till Swedbank")
    assertThat(sanitisedPageText("a".repeat(100), 60)).isEqualTo("a".repeat(57) + "...")
    assertThat(sanitisedPageText("   ", 60)).isNull()
    assertThat(sanitisedPageText(null, 60)).isNull()
  }

  @Test
  fun `a route keeps its path and hash without query or ids`() {
    assertThat(sanitisedRoute("/checkout/0a1b2c3d4e5f#/select-bank?x=1")).isEqualTo("/checkout/{id}#/select-bank")
    assertThat(sanitisedRoute("")).isNull()
  }

  @Test
  fun `a button label with any digit is replaced whole`() {
    assertThat(sanitisedButtonLabel("Konto 1")).isEqualTo("#")
    assertThat(sanitisedButtonLabel("Lönekonto 8327-9 123 456")).isEqualTo("#")
    assertThat(sanitisedButtonLabel("Steg 2")).isEqualTo("#")
  }

  @Test
  fun `an empty button label is a dash`() {
    assertThat(sanitisedButtonLabel("")).isEqualTo("-")
    assertThat(sanitisedButtonLabel("  \n ")).isEqualTo("-")
    assertThat(sanitisedButtonLabel(null)).isEqualTo("-")
    assertThat(sanitisedButtonLabel("|\"|")).isEqualTo("-")
  }

  @Test
  fun `a button label is collapsed, capped and loses pipes and quotes`() {
    assertThat(sanitisedButtonLabel("  Öppna \n BankID ")).isEqualTo("Öppna BankID")
    assertThat(sanitisedButtonLabel("Fortsätt|Avbryt")).isEqualTo("FortsättAvbryt")
    assertThat(sanitisedButtonLabel("Säg \"hej\"")).isEqualTo("Säg hej")
    assertThat(sanitisedButtonLabel("Använd BankID på en annan enhet")).isEqualTo("Använd BankID på en a...")
    assertThat(sanitisedButtonLabel("Använd BankID på en annan enhet").length).isEqualTo(24)
    assertThat(sanitisedButtonLabel("Skickat till a@example.se")).isEqualTo("Skickat till {email}")
  }
}
