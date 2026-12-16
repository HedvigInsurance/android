package com.hedvig.android.feature.claim.chat

import arrow.core.Either
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.hedvig.android.feature.claim.chat.data.AudioPath
import com.hedvig.android.feature.claim.chat.data.AudioRecordingStepState.AudioRecording
import com.hedvig.android.feature.claim.chat.data.AudioRecordingStepState.FreeTextDescription
import com.hedvig.android.feature.claim.chat.data.ClaimChatErrorMessage
import com.hedvig.android.feature.claim.chat.data.FreeTextErrorType
import com.hedvig.android.feature.claim.chat.data.StepContent
import com.hedvig.android.feature.claim.chat.data.StepId
import com.hedvig.android.logger.TestLogcatLoggingRule
import kotlin.time.Instant
import org.junit.Rule
import org.junit.Test

internal class ClaimChatPresenterAudioTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  private val fixture = ClaimChatPresenterFixture()
  private val describe = StepId("describe")

  private val playback = AudioRecording.Playback(
    audioPath = AudioPath.FilePath("/recordings/claim.aac"),
    isPlaying = false,
    isPrepared = true,
    hasError = false,
  )

  private fun PresenterRobot.describeStep(): StepContent.AudioRecording =
    chat().contentOf<StepContent.AudioRecording>("describe")

  @Test
  fun `a free text answer can be sent only once it is long enough`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent(freeTextMinLength = 10)))

    send(ClaimChatEvent.AudioRecording.SwitchToFreeText(describe))
    assertThat(describeStep().recordingState)
      .isEqualTo(FreeTextDescription(errorType = null, canSubmit = false, freeText = null))

    send(ClaimChatEvent.UpdateFreeText("Too short"))
    assertThat(describeStep().recordingState).isEqualTo(
      FreeTextDescription(
        errorType = FreeTextErrorType.TooShort(10),
        canSubmit = false,
        hasError = true,
        freeText = "Too short",
      ),
    )

    send(ClaimChatEvent.UpdateFreeText("My phone fell in the lake"))
    assertThat(describeStep().recordingState).isEqualTo(
      FreeTextDescription(errorType = null, canSubmit = true, hasError = false, freeText = "My phone fell in the lake"),
    )
  }

  @Test
  fun `a sent free text answer moves on and clears the recorder`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent(freeTextMinLength = 3)))
    send(ClaimChatEvent.AudioRecording.SwitchToFreeText(describe))
    send(ClaimChatEvent.UpdateFreeText("It broke"))

    send(ClaimChatEvent.AudioRecording.SubmitTextInput(describe))
    assertThat(chat().currentContinueButtonLoading).isTrue()
    assertThat(fixture.submitAudioRecording.submissions.single().freeText).isEqualTo("It broke")

    fixture.submitAudioRecording.respond(intentWithStep(step("next", fileUploadContent())))
    val chat = chat()
    assertThat(chat.stepIds).containsExactly("describe", "next")
    assertThat(chat.currentContinueButtonLoading).isFalse()
    assertThat(fixture.audioRecordingManager.resetCount).isEqualTo(1)
  }

  @Test
  fun `nothing is sent before any free text is written`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent()))

    send(ClaimChatEvent.AudioRecording.SubmitTextInput(describe))

    assertThat(fixture.submitAudioRecording.submissions).containsExactly()
    assertThat(chat().currentContinueButtonLoading).isFalse()
  }

  @Test
  fun `cancelling a free text answer in flight drops the answer when it lands`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent(freeTextMinLength = 3)))
    send(ClaimChatEvent.AudioRecording.SwitchToFreeText(describe))
    send(ClaimChatEvent.UpdateFreeText("It broke"))
    send(ClaimChatEvent.AudioRecording.SubmitTextInput(describe))
    assertThat(chat().currentContinueButtonLoading).isTrue()

    send(ClaimChatEvent.AudioRecording.CancelTextSubmission)
    assertThat(chat().currentContinueButtonLoading).isFalse()

    fixture.submitAudioRecording.respond(intentWithStep(step("next", fileUploadContent())))
    val chat = chat()
    assertThat(chat.stepIds).containsExactly("describe")
    assertThat(chat.errorSubmittingStep).isNull()
    assertThat(fixture.audioRecordingManager.resetCount).isEqualTo(0)
  }

  @Test
  fun `a failed free text answer keeps what was written`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent(freeTextMinLength = 3)))
    send(ClaimChatEvent.AudioRecording.SwitchToFreeText(describe))
    send(ClaimChatEvent.UpdateFreeText("It broke"))

    send(ClaimChatEvent.AudioRecording.SubmitTextInput(describe))
    fixture.submitAudioRecording.respond(Either.Left(ClaimChatErrorMessage.ConnectionError))

    val chat = chat()
    assertThat(chat.errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.ConnectionError)
    assertThat(chat.currentContinueButtonLoading).isFalse()
    assertThat((describeStep().recordingState as FreeTextDescription).freeText).isEqualTo("It broke")
  }

  @Test
  fun `the voice card follows the recorder from opening through to playback`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent()))

    send(ClaimChatEvent.AudioRecording.OpenRecorder(describe))
    assertThat(describeStep().isRecorderOpen).isTrue()
    assertThat(describeStep().recordingState).isEqualTo(AudioRecording.NotRecording)

    send(ClaimChatEvent.AudioRecording.StartRecording(describe))
    state()
    val recording = AudioRecording.Recording(listOf(3, 7), Instant.fromEpochSeconds(0), "/recordings/claim.aac")
    checkNotNull(fixture.audioRecordingManager.reportRecordingState).invoke(recording)
    assertThat(describeStep().recordingState).isEqualTo(recording)

    send(ClaimChatEvent.AudioRecording.StopRecording(describe))
    state()
    checkNotNull(fixture.audioRecordingManager.reportPlaybackState).invoke(playback)
    assertThat(describeStep().recordingState).isEqualTo(playback)
    assertThat(describeStep().isRecorderOpen).isTrue()
  }

  @Test
  fun `dismissing the voice card throws the recording away and closes the card`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent(recordingState = playback, isRecorderOpen = true)))

    send(ClaimChatEvent.AudioRecording.DiscardRecording(describe))

    assertThat(fixture.audioRecordingManager.resetCount).isEqualTo(1)
    assertThat(describeStep().recordingState).isEqualTo(AudioRecording.NotRecording)
    assertThat(describeStep().isRecorderOpen).isFalse()
  }

  @Test
  fun `starting over throws the recording away and keeps the card up`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent(recordingState = playback, isRecorderOpen = true)))

    send(ClaimChatEvent.AudioRecording.RedoRecording(describe))

    assertThat(fixture.audioRecordingManager.resetCount).isEqualTo(1)
    assertThat(describeStep().recordingState).isEqualTo(AudioRecording.NotRecording)
    assertThat(describeStep().isRecorderOpen).isTrue()
  }

  @Test
  fun `a finished recording is uploaded to the step's address and the next step follows`() = fixture.runPresenterTest {
    val recordedFile = FakeCommonFile("claim.aac")
    fixture.audioRecordingManager.fileOnDisk = recordedFile
    startWith(fixture, step("describe", audioContent(recordingState = playback, isRecorderOpen = true)))

    send(ClaimChatEvent.AudioRecording.SubmitAudioFile(describe))
    assertThat(chat().currentContinueButtonLoading).isTrue()
    val submission = fixture.submitAudioRecording.submissions.single()
    assertThat(submission.file).isEqualTo(recordedFile)
    assertThat(submission.uploadUrl).isEqualTo("/audio-upload")

    fixture.submitAudioRecording.respond(intentWithStep(step("next", fileUploadContent())))
    assertThat(chat().stepIds).containsExactly("describe", "next")
    assertThat(chat().currentContinueButtonLoading).isFalse()
    assertThat(fixture.audioRecordingManager.resetCount).isEqualTo(1)
  }

  @Test
  fun `a failed recording upload keeps the recording so it can be sent again`() = fixture.runPresenterTest {
    fixture.audioRecordingManager.fileOnDisk = FakeCommonFile("claim.aac")
    startWith(fixture, step("describe", audioContent(recordingState = playback, isRecorderOpen = true)))

    send(ClaimChatEvent.AudioRecording.SubmitAudioFile(describe))
    fixture.submitAudioRecording.respond(Either.Left(ClaimChatErrorMessage.ConnectionError))

    val chat = chat()
    assertThat(chat.errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.ConnectionError)
    assertThat(chat.currentContinueButtonLoading).isFalse()
    assertThat(fixture.audioRecordingManager.resetCount).isEqualTo(0)
    assertThat(describeStep().recordingState).isEqualTo(playback)
  }

  @Test
  fun `sending a recording that is gone from disk shows the recorder's error state`() = fixture.runPresenterTest {
    fixture.audioRecordingManager.fileOnDisk = null
    startWith(fixture, step("describe", audioContent(recordingState = playback, isRecorderOpen = true)))

    send(ClaimChatEvent.AudioRecording.SubmitAudioFile(describe))

    assertThat(describeStep().recordingState).isEqualTo(playback.copy(isPrepared = false, hasError = true))
    assertThat(fixture.submitAudioRecording.submissions).containsExactly()
    assertThat(chat().currentContinueButtonLoading).isFalse()
  }

  @Test
  fun `switching back from free text shows the recorder again`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent()))
    send(ClaimChatEvent.AudioRecording.SwitchToFreeText(describe))
    assertThat(describeStep().recordingState).isInstanceOf<FreeTextDescription>()

    send(ClaimChatEvent.AudioRecording.SwitchToAudioRecording(describe))

    assertThat(describeStep().recordingState).isEqualTo(AudioRecording.NotRecording)
  }

  @Test
  fun `a skipped description step closes the voice card`() = fixture.runPresenterTest {
    startWith(fixture, step("describe", audioContent(recordingState = playback, isRecorderOpen = true)))

    send(ClaimChatEvent.Skip(describe))
    fixture.skipStep.respond(intentWithStep(step("next", fileUploadContent())))

    assertThat(describeStep().recordingState).isEqualTo(AudioRecording.NotRecording)
    assertThat(describeStep().isRecorderOpen).isFalse()
  }
}
