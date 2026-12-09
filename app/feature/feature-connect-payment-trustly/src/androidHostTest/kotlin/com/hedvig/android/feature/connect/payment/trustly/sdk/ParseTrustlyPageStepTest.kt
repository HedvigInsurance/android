package com.hedvig.android.feature.connect.payment.trustly.sdk

import androidx.test.ext.junit.runners.AndroidJUnit4
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ParseTrustlyPageStepTest {
  @Test
  fun `the script's result is parsed and sanitised`() {
    val step = parseTrustlyPageStep(
      """["Anslut till Swedbank 1234 5678","/checkout#/bank?id=1","Trustly",2,3,1,"Konto 12","Vill du gå tillbaka?"]""",
    )

    assertThat(step).isNotNull()
    assertThat(step!!.heading).isEqualTo("Anslut till Swedbank {n}")
    assertThat(step.route).isEqualTo("/checkout#/bank")
    assertThat(step.title).isEqualTo("Trustly")
    assertThat(step.inputs).isEqualTo(2)
    assertThat(step.buttons).isEqualTo(3)
    assertThat(step.frames).isEqualTo(1)
    assertThat(step.subheading).isEqualTo("Konto {n}")
    assertThat(step.dialog).isEqualTo("Vill du gå tillbaka?")
  }

  @Test
  fun `a failed or empty result is no step`() {
    assertThat(parseTrustlyPageStep("null")).isNull()
    assertThat(parseTrustlyPageStep(null)).isNull()
    assertThat(parseTrustlyPageStep("not json")).isNull()
    assertThat(parseTrustlyPageStep("""["","blank","",0,0,0,"",""]""")).isNull()
    assertThat(parseTrustlyPageStep("""["","/checkout","",-1,-1,-1]""")!!.heading).isNull()
  }
}
