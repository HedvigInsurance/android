package com.hedvig.android.feature.claim.chat

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isInstanceOf
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.apollographql.apollo.annotations.ApolloExperimental
import com.apollographql.apollo.testing.enqueueTestNetworkError
import com.apollographql.apollo.testing.enqueueTestResponse
import com.hedvig.android.apollo.octopus.test.OctopusFakeResolver
import com.hedvig.android.core.uidata.UiFile
import com.hedvig.android.feature.claim.chat.data.ClaimChatErrorMessage
import com.hedvig.android.feature.claim.chat.data.ClaimIntentOutcome
import com.hedvig.android.feature.claim.chat.data.StepContent
import com.hedvig.android.feature.claim.chat.data.StepId
import com.hedvig.android.logger.TestLogcatLoggingRule
import octopus.ClaimIntentSubmitFileUploadMutation
import octopus.builder.Data
import octopus.builder.buildClaim
import octopus.builder.buildClaimIntent
import octopus.builder.buildClaimIntentMutationOutput
import octopus.builder.buildUserError
import octopus.type.ClaimIntentSubmitFileUploadInput
import org.junit.Rule
import org.junit.Test

@OptIn(ApolloExperimental::class)
internal class ClaimChatPresenterFileUploadTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  private val fixture = ClaimChatPresenterFixture()
  private val upload = StepId("upload")
  private val receipt = "content://media/picker/receipt.jpg"
  private val damage = "content://media/picker/damage.jpg"

  private val mutation = ClaimIntentSubmitFileUploadMutation(ClaimIntentSubmitFileUploadInput("upload", emptyList()))

  private fun acceptSubmissionCreatingClaim(claimId: String) {
    fixture.apolloClient.enqueueTestResponse(
      mutation,
      ClaimIntentSubmitFileUploadMutation.Data(OctopusFakeResolver) {
        claimIntentSubmitFileUpload = buildClaimIntentMutationOutput {
          userError = null
          intent = buildClaimIntent {
            id = "intent"
            currentStep = null
            previousSteps = emptyList()
            displayName = null
            progress = 1.0
            createdClaim = buildClaim { id = claimId }
          }
        }
      },
    )
  }

  private fun rejectSubmission() {
    fixture.apolloClient.enqueueTestResponse(
      mutation,
      ClaimIntentSubmitFileUploadMutation.Data(OctopusFakeResolver) {
        claimIntentSubmitFileUpload = buildClaimIntentMutationOutput {
          userError = buildUserError { message = "Too many files" }
          intent = null
        }
      },
    )
  }

  private fun PresenterRobot.uploadStep(): StepContent.FileUpload = chat().contentOf<StepContent.FileUpload>("upload")

  @Test
  fun `a picked file is listed once however often it is picked, and can be removed`() = fixture.runPresenterTest {
    startWith(fixture, step("upload", fileUploadContent()))

    send(ClaimChatEvent.AddFile(upload, receipt))
    send(ClaimChatEvent.AddFile(upload, receipt))
    assertThat(uploadStep().localFiles).containsExactly(
      UiFile(name = "receipt.jpg", localPath = receipt, url = null, mimeType = "image/jpeg", id = receipt),
    )

    send(ClaimChatEvent.RemoveFile(upload, receipt))
    assertThat(uploadStep().localFiles).containsExactly()
  }

  @Test
  fun `a picked file that cannot be read shows an error`() = fixture.runPresenterTest {
    fixture.fileService.failToReadMetadata = true
    startWith(fixture, step("upload", fileUploadContent()))

    send(ClaimChatEvent.AddFile(upload, receipt))

    assertThat(chat().errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.GeneralError)
    assertThat(uploadStep().localFiles).containsExactly()
  }

  @Test
  fun `submitted files are uploaded and the claim is created`() = fixture.runPresenterTest {
    startWith(fixture, step("upload", fileUploadContent()))
    send(ClaimChatEvent.AddFile(upload, receipt))
    fixture.fileHost.accept("receipt-id")
    acceptSubmissionCreatingClaim("claim-1")

    send(ClaimChatEvent.SubmitFile(upload))
    assertThat(chat().currentContinueButtonLoading).isTrue()

    val chat = awaitChat("the claim is created") { it.outcome != null }
    assertThat((chat.outcome as ClaimIntentOutcome.Claim).claimId).isEqualTo("claim-1")
    assertThat(chat.currentContinueButtonLoading).isFalse()
    assertThat(chat.errorSubmittingStep).isNull()
    assertThat(fixture.fileHost.uploadCount).isEqualTo(1)
  }

  @Test
  fun `a dropped connection offers a retry, which sends the files again`() = fixture.runPresenterTest {
    startWith(fixture, step("upload", fileUploadContent()))
    send(ClaimChatEvent.AddFile(upload, receipt))
    fixture.fileHost.dropConnection()

    send(ClaimChatEvent.SubmitFile(upload))
    val failed = awaitChat("the upload fails") { it.errorSubmittingStep != null }
    assertThat(failed.errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.ConnectionError)
    assertThat(failed.canRetryFailedSubmission).isTrue()
    assertThat(failed.currentContinueButtonLoading).isFalse()

    fixture.fileHost.accept("receipt-id")
    acceptSubmissionCreatingClaim("claim-1")
    send(ClaimChatEvent.RetryFailedSubmission)
    val retrying = chat()
    assertThat(retrying.errorSubmittingStep).isNull()
    assertThat(retrying.canRetryFailedSubmission).isFalse()

    val chat = awaitChat("the claim is created") { it.outcome != null }
    assertThat(chat.outcome).isNotNull().isInstanceOf<ClaimIntentOutcome.Claim>()
    assertThat(fixture.fileHost.uploadCount).isEqualTo(2)
  }

  @Test
  fun `a rejected submission can only be dismissed`() = fixture.runPresenterTest {
    startWith(fixture, step("upload", fileUploadContent()))
    send(ClaimChatEvent.AddFile(upload, receipt))
    fixture.fileHost.accept("receipt-id")
    rejectSubmission()

    send(ClaimChatEvent.SubmitFile(upload))
    val failed = awaitChat("the submission is rejected") { it.errorSubmittingStep != null }
    assertThat(failed.errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.GeneralError)
    assertThat(failed.canRetryFailedSubmission).isFalse()

    send(ClaimChatEvent.RetryFailedSubmission)
    assertThat(chat().errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.GeneralError)
    assertThat(chat().currentContinueButtonLoading).isFalse()
    assertThat(fixture.fileHost.uploadCount).isEqualTo(1)

    send(ClaimChatEvent.DismissErrorDialog)
    assertThat(chat().errorSubmittingStep).isNull()
  }

  @Test
  fun `files that made it before a failure are not uploaded again on retry`() = fixture.runPresenterTest {
    startWith(fixture, step("upload", fileUploadContent()))
    send(ClaimChatEvent.AddFile(upload, receipt))
    send(ClaimChatEvent.AddFile(upload, damage))
    fixture.fileHost.accept("receipt-id")
    fixture.fileHost.dropConnection()

    send(ClaimChatEvent.SubmitFile(upload))
    awaitChat("the second upload fails") { it.errorSubmittingStep != null }
    val afterFailure = uploadStep()
    assertThat(afterFailure.remoteFiles.map { it.localPath to it.id }).containsExactly(receipt to "receipt-id")
    assertThat(afterFailure.localFiles.map { it.localPath }).containsExactly(damage)

    fixture.fileHost.accept("damage-id")
    acceptSubmissionCreatingClaim("claim-1")
    send(ClaimChatEvent.RetryFailedSubmission)

    awaitChat("the claim is created") { it.outcome != null }
    assertThat(fixture.fileHost.uploadCount).isEqualTo(3)
  }

  @Test
  fun `a submission that loses its connection after the uploads retries without uploading again`() =
    fixture.runPresenterTest {
      startWith(fixture, step("upload", fileUploadContent()))
      send(ClaimChatEvent.AddFile(upload, receipt))
      fixture.fileHost.accept("receipt-id")
      fixture.apolloClient.enqueueTestNetworkError()

      send(ClaimChatEvent.SubmitFile(upload))
      val failed = awaitChat("the submission fails") { it.errorSubmittingStep != null }
      assertThat(failed.errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.ConnectionError)
      assertThat(failed.canRetryFailedSubmission).isTrue()
      assertThat(uploadStep().localFiles).containsExactly()

      acceptSubmissionCreatingClaim("claim-1")
      send(ClaimChatEvent.RetryFailedSubmission)

      awaitChat("the claim is created") { it.outcome != null }
      assertThat(fixture.fileHost.uploadCount).isEqualTo(1)
    }

  @Test
  fun `dismissing a connection error withdraws the retry`() = fixture.runPresenterTest {
    startWith(fixture, step("upload", fileUploadContent()))
    send(ClaimChatEvent.AddFile(upload, receipt))
    fixture.fileHost.dropConnection()
    send(ClaimChatEvent.SubmitFile(upload))
    awaitChat("the upload fails") { it.canRetryFailedSubmission }

    send(ClaimChatEvent.DismissErrorDialog)
    val dismissed = chat()
    assertThat(dismissed.errorSubmittingStep).isNull()
    assertThat(dismissed.canRetryFailedSubmission).isFalse()

    send(ClaimChatEvent.RetryFailedSubmission)
    assertThat(chat().currentContinueButtonLoading).isFalse()
    assertThat(fixture.fileHost.uploadCount).isEqualTo(1)
  }

  @Test
  fun `a skipped upload step forgets its files`() = fixture.runPresenterTest {
    startWith(fixture, step("upload", fileUploadContent()))
    send(ClaimChatEvent.AddFile(upload, receipt))

    send(ClaimChatEvent.Skip(upload))
    fixture.skipStep.respond(intentWithStep(step("next", summaryContent())))

    assertThat(uploadStep().allFiles).containsExactly()
    assertThat(chat().stepIds).containsExactly("upload", "next")
    assertThat(chat().currentStep?.id?.value).isEqualTo("next")
    assertThat(chat().currentContinueButtonLoading).isFalse()
    assertThat(chat().currentSkipButtonLoading).isFalse()
  }
}
