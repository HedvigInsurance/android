package com.hedvig.android.feature.claim.chat

import arrow.core.Either
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.hedvig.android.feature.claim.chat.data.ClaimChatErrorMessage
import com.hedvig.android.feature.claim.chat.data.ClaimIntent
import com.hedvig.android.feature.claim.chat.data.ClaimIntentId
import com.hedvig.android.feature.claim.chat.data.ClaimIntentOutcome
import com.hedvig.android.feature.claim.chat.data.StepId
import com.hedvig.android.logger.TestLogcatLoggingRule
import kotlin.time.Instant
import org.junit.Rule
import org.junit.Test

internal class ClaimChatPresenterStartTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  private val fixture = ClaimChatPresenterFixture()

  @Test
  fun `a started claim shows its first step and the intent's metadata`() = fixture.runPresenterTest(
    presenter = fixture.presenter(developmentFlow = true),
  ) {
    assertThat(state()).isEqualTo(ClaimChatUiState.Initializing)

    fixture.startClaimIntent.respond(
      intentWithStep(
        step("first", selectContent("a")),
        progress = 0.2f,
        displayName = "Water damage",
        resumable = true,
      ),
    )

    val chat = chat()
    assertThat(fixture.startClaimIntent.developmentFlowArguments).containsExactly(true)
    assertThat(chat.claimIntentId).isEqualTo(ClaimIntentId("intent"))
    assertThat(chat.stepIds).containsExactly("first")
    assertThat(chat.currentStep?.id?.value).isEqualTo("first")
    assertThat(chat.progress).isEqualTo(0.2f)
    assertThat(chat.title).isEqualTo("Water damage")
    assertThat(chat.isResumable).isTrue()
    assertThat(chat.outcome).isNull()
  }

  @Test
  fun `a claim that is already decided at start goes straight to its outcome`() = fixture.runPresenterTest {
    val outcome = ClaimIntentOutcome.Claim("claim", Instant.fromEpochSeconds(0))
    fixture.startClaimIntent.respond(Either.Right(intent(ClaimIntent.Next.Outcome(outcome))))

    val chat = chat()
    assertThat(chat.outcome).isEqualTo(outcome)
    assertThat(chat.stepIds).containsExactly()
    assertThat(chat.currentStep).isNull()
  }

  @Test
  fun `a failed start can be retried`() = fixture.runPresenterTest {
    fixture.startClaimIntent.respond(Either.Left(ClaimChatErrorMessage.ConnectionError))
    assertThat(state()).isEqualTo(ClaimChatUiState.FailedToStart)

    send(ClaimChatEvent.RetryInitializing)
    assertThat(state()).isEqualTo(ClaimChatUiState.Initializing)

    fixture.startClaimIntent.respond(intentWithStep(step("first", selectContent("a"))))
    assertThat(chat().stepIds).containsExactly("first")
    assertThat(fixture.startClaimIntent.developmentFlowArguments).containsExactly(false, false)
  }

  @Test
  fun `a resumed claim shows the steps already answered, leaving out finished tasks`() = fixture.runPresenterTest(
    presenter = fixture.presenter(resumeClaim = true),
  ) {
    fixture.resumeClaim.respond(
      Either.Right(
        intent(
          next = ClaimIntent.Next.Step(step("current", fileUploadContent())),
          displayName = "Bike theft",
          previousSteps = listOf(
            step("answered", selectContent("a", selectedOptionId = "a")),
            step("task", taskContent("Checking your insurance", isCompleted = true)),
            step("described", audioContent()),
          ),
        ),
      ),
    )

    val chat = chat()
    assertThat(chat.stepIds).containsExactly("answered", "described", "current")
    assertThat(chat.title).isEqualTo("Bike theft")
    assertThat(fixture.startClaimIntent.developmentFlowArguments).containsExactly()
  }

  @Test
  fun `resuming fails to start when there is no claim to resume`() = fixture.runPresenterTest(
    presenter = fixture.presenter(resumeClaim = true),
  ) {
    fixture.resumeClaim.respond(Either.Right(null))

    assertThat(state()).isEqualTo(ClaimChatUiState.FailedToStart)
  }

  @Test
  fun `resuming fails to start when the claim cannot be fetched`() = fixture.runPresenterTest(
    presenter = fixture.presenter(resumeClaim = true),
  ) {
    fixture.resumeClaim.respond(Either.Left(ClaimChatErrorMessage.GeneralError))

    assertThat(state()).isEqualTo(ClaimChatUiState.FailedToStart)
  }

  @Test
  fun `the title is kept when a later step comes back without one`() = fixture.runPresenterTest {
    fixture.startClaimIntent.respond(
      intentWithStep(step("first", selectContent("a", selectedOptionId = "a")), displayName = "Water damage"),
    )
    assertThat(chat().title).isEqualTo("Water damage")

    send(ClaimChatEvent.SubmitSelect(StepId("first")))
    fixture.submitSelect.respond(intentWithStep(step("second", fileUploadContent()), progress = 0.6f))

    val chat = chat()
    assertThat(chat.stepIds).containsExactly("first", "second")
    assertThat(chat.progress).isEqualTo(0.6f)
    assertThat(chat.title).isEqualTo("Water damage")
  }

  @Test
  fun `resuming is offered only while its feature flag is on`() {
    val flaggedFixture = ClaimChatPresenterFixture(resumeClaimEnabled = true)
    flaggedFixture.runPresenterTest {
      assertThat(startWith(flaggedFixture, step("first", selectContent("a"))).resumeClaimEnabled).isTrue()
    }
    fixture.runPresenterTest {
      assertThat(startWith(fixture, step("first", selectContent("a"))).resumeClaimEnabled).isFalse()
    }
  }

  @Test
  fun `a chat restored from an earlier state does not start a new claim`() = fixture.runPresenterTest(
    initialState = ClaimChatUiState.ClaimChat(
      claimIntentId = ClaimIntentId("restored"),
      steps = listOf(step("first", selectContent("a"))),
      currentStep = null,
      outcome = null,
      errorSubmittingStep = null,
      canRetryFailedSubmission = false,
      showConfirmEditDialogForStep = null,
      stepsWithShownAnimations = emptyList(),
      progress = 0.5f,
      searchQuery = null,
      title = "Restored",
      isResumable = true,
      resumeClaimEnabled = false,
    ),
  ) {
    val chat = chat()
    assertThat(chat.claimIntentId).isEqualTo(ClaimIntentId("restored"))
    assertThat(chat.stepIds).containsExactly("first")
    assertThat(chat.title).isEqualTo("Restored")
    assertThat(chat.progress).isEqualTo(0.5f)
    assertThat(fixture.startClaimIntent.developmentFlowArguments).containsExactly()
    assertThat(state()).isInstanceOf<ClaimChatUiState.ClaimChat>()
  }
}
