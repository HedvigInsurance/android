package com.hedvig.android.feature.claim.chat

import arrow.core.Either
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.hedvig.android.feature.claim.chat.data.ClaimChatErrorMessage
import com.hedvig.android.feature.claim.chat.data.ClaimIntentId
import com.hedvig.android.feature.claim.chat.data.StepContent
import com.hedvig.android.feature.claim.chat.data.StepId
import com.hedvig.android.feature.claim.chat.data.TaskStepContent
import com.hedvig.android.logger.TestLogcatLoggingRule
import org.junit.Rule
import org.junit.Test

internal class ClaimChatPresenterTaskTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  private val fixture = ClaimChatPresenterFixture()

  private fun taskUpdate(vararg descriptions: String, isCompleted: Boolean = false): Either.Right<TaskStepContent> {
    val task = taskContent(*descriptions, isCompleted = isCompleted)
    return Either.Right(TaskStepContent(step("task", task), task))
  }

  private fun PresenterRobot.task(): StepContent.Task = chat().contentOf<StepContent.Task>("task")

  @Test
  fun `a running task gathers its progress and hands over to the next step once it completes`() =
    fixture.runPresenterTest {
      startWith(fixture, step("task", taskContent("Reading your answers")))
      assertThat(fixture.getClaimIntent.requestedIds.first()).isEqualTo(ClaimIntentId("intent"))

      fixture.getClaimIntent.emit(taskUpdate("Checking your insurance"))
      assertThat(task().descriptions).containsExactly("Reading your answers", "Checking your insurance")
      assertThat(fixture.submitTask.submittedStepIds).containsExactly()

      fixture.getClaimIntent.emit(taskUpdate("Checking your insurance", "Done", isCompleted = true))
      assertThat(task().descriptions).containsExactly("Reading your answers", "Checking your insurance", "Done")
      assertThat(fixture.submitTask.submittedStepIds).containsExactly("task")

      fixture.submitTask.respond(intentWithStep(step("next", selectContent("a"))))
      val chat = chat()
      assertThat(chat.stepIds).containsExactly("task", "next")
      assertThat(chat.steps.last().showSpinForThisStep).isFalse()
    }

  @Test
  fun `a step that follows an answered step spins in`() = fixture.runPresenterTest {
    startWith(fixture, step("pick", selectContent("a", selectedOptionId = "a")))

    send(ClaimChatEvent.SubmitSelect(StepId("pick")))
    fixture.submitSelect.respond(intentWithStep(step("next", fileUploadContent())))

    assertThat(chat().steps.last().showSpinForThisStep).isTrue()
  }

  @Test
  fun `a task that cannot be followed shows an error, and retrying follows it again`() = fixture.runPresenterTest {
    startWith(fixture, step("task", taskContent("Reading your answers")))

    fixture.getClaimIntent.emit(Either.Left(ClaimChatErrorMessage.ConnectionError))
    assertThat(task().failedToSubmit).isTrue()
    assertThat(chat().errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.ConnectionError)
    val followedBeforeRetry = fixture.getClaimIntent.requestedIds.size

    send(ClaimChatEvent.DismissErrorDialog)
    send(ClaimChatEvent.RetrySubmittingTaskStep(StepId("task")))
    assertThat(task().failedToSubmit).isFalse()
    assertThat(task().isCompleted).isFalse()
    assertThat(fixture.getClaimIntent.requestedIds).hasSize(followedBeforeRetry + 1)

    fixture.getClaimIntent.emit(taskUpdate("Checking your insurance"))
    assertThat(task().descriptions).containsExactly("Reading your answers", "Checking your insurance")
  }

  @Test
  fun `a completed task that fails to submit shows an error`() = fixture.runPresenterTest {
    startWith(fixture, step("task", taskContent("Done", isCompleted = true)))
    assertThat(fixture.submitTask.submittedStepIds).containsExactly("task")

    fixture.submitTask.respond(Either.Left(ClaimChatErrorMessage.GeneralError))

    assertThat(task().failedToSubmit).isTrue()
    assertThat(chat().errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.GeneralError)
    assertThat(chat().stepIds).containsExactly("task")
  }

  @Test
  fun `a finished task animation is remembered on the task`() = fixture.runPresenterTest {
    startWith(fixture, step("task", taskContent("Reading your answers")))

    send(ClaimChatEvent.FinishTaskAnimation)

    assertThat(task().isAnimationFinished).isTrue()
  }
}
