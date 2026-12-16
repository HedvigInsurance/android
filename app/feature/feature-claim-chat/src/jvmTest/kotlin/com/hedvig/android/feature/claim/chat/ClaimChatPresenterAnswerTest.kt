package com.hedvig.android.feature.claim.chat

import arrow.core.Either
import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.design.system.hedvig.DatePickerUiState
import com.hedvig.android.feature.claim.chat.data.ClaimChatErrorMessage
import com.hedvig.android.feature.claim.chat.data.ClaimIntent
import com.hedvig.android.feature.claim.chat.data.ClaimIntentOutcome
import com.hedvig.android.feature.claim.chat.data.FieldId
import com.hedvig.android.feature.claim.chat.data.FormFieldSearchResult
import com.hedvig.android.feature.claim.chat.data.FormSubmissionData.FieldToSubmit
import com.hedvig.android.feature.claim.chat.data.StepContent
import com.hedvig.android.feature.claim.chat.data.StepContent.Form.FieldError
import com.hedvig.android.feature.claim.chat.data.StepContent.Form.FieldType
import com.hedvig.android.feature.claim.chat.data.StepId
import com.hedvig.android.logger.TestLogcatLoggingRule
import java.util.Locale
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test

internal class ClaimChatPresenterAnswerTest {
  @get:Rule
  val testLogcatLogger = TestLogcatLoggingRule()

  private val fixture = ClaimChatPresenterFixture()

  @Test
  fun `a selected option is sent and the next step follows it`() = fixture.runPresenterTest {
    startWith(fixture, step("pick", selectContent("phone", "bike")))

    send(ClaimChatEvent.Select(StepId("pick"), "bike"))
    assertThat(chat().contentOf<StepContent.ContentSelect>("pick").selectedOptionId).isEqualTo("bike")

    send(ClaimChatEvent.SubmitSelect(StepId("pick")))
    assertThat(chat().currentContinueButtonLoading).isTrue()
    assertThat(fixture.submitSelect.submissions).containsExactly(StepId("pick") to "bike")

    fixture.submitSelect.respond(intentWithStep(step("next", fileUploadContent())))
    val chat = chat()
    assertThat(chat.currentContinueButtonLoading).isFalse()
    assertThat(chat.stepIds).containsExactly("pick", "next")
    assertThat(chat.currentStep?.id).isEqualTo(StepId("next"))
  }

  @Test
  fun `nothing is sent while no option is selected`() = fixture.runPresenterTest {
    startWith(fixture, step("pick", selectContent("phone", "bike")))

    send(ClaimChatEvent.SubmitSelect(StepId("pick")))

    assertThat(chat().currentContinueButtonLoading).isFalse()
    assertThat(fixture.submitSelect.submissions).containsExactly()
  }

  @Test
  fun `a rejected answer shows an error that can only be dismissed`() = fixture.runPresenterTest {
    startWith(fixture, step("pick", selectContent("phone", selectedOptionId = "phone")))

    send(ClaimChatEvent.SubmitSelect(StepId("pick")))
    fixture.submitSelect.respond(Either.Left(ClaimChatErrorMessage.GeneralError))

    val failed = chat()
    assertThat(failed.errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.GeneralError)
    assertThat(failed.canRetryFailedSubmission).isFalse()
    assertThat(failed.currentContinueButtonLoading).isFalse()
    assertThat(failed.stepIds).containsExactly("pick")

    send(ClaimChatEvent.DismissErrorDialog)
    assertThat(chat().errorSubmittingStep).isNull()
  }

  @Test
  fun `a form with a missing required answer is not sent`() = fixture.runPresenterTest {
    startWith(
      fixture,
      step(
        "form",
        formContent(
          field("required", FieldType.TEXT, isRequired = true, selectedOptions = listOf(option(""))),
          field("optional", FieldType.TEXT),
        ),
      ),
    )

    send(ClaimChatEvent.SubmitForm(StepId("form")))

    val fields = chat().contentOf<StepContent.Form>("form").fields
    assertThat(fields.map { it.hasError }).containsExactly(FieldError.Missing, null)
    assertThat(fixture.submitForm.submissions).containsExactly()
    assertThat(chat().currentContinueButtonLoading).isFalse()
  }

  @Test
  fun `a number answer with anything but digits is flagged as it is typed and blocks sending`() =
    fixture.runPresenterTest {
      startWith(fixture, step("form", formContent(field("price", FieldType.NUMBER))))

      send(ClaimChatEvent.UpdateFieldAnswer(StepId("form"), FieldId("price"), option("1 500:-")))
      assertThat(chat().contentOf<StepContent.Form>("form").fields.single().hasError).isEqualTo(FieldError.NotANumber)

      send(ClaimChatEvent.SubmitForm(StepId("form")))
      assertThat(fixture.submitForm.submissions).containsExactly()

      send(ClaimChatEvent.UpdateFieldAnswer(StepId("form"), FieldId("price"), option("1500")))
      assertThat(chat().contentOf<StepContent.Form>("form").fields.single().hasError).isNull()
    }

  @Test
  fun `a number answer outside its bounds is flagged on sending`() = fixture.runPresenterTest {
    startWith(
      fixture,
      step(
        "form",
        formContent(
          field("tooBig", FieldType.NUMBER, maxValue = "100", selectedOptions = listOf(option("101"))),
          field("tooSmall", FieldType.NUMBER, minValue = "10", selectedOptions = listOf(option("9"))),
          field("inside", FieldType.NUMBER, minValue = "10", maxValue = "100", selectedOptions = listOf(option("50"))),
        ),
      ),
    )

    send(ClaimChatEvent.SubmitForm(StepId("form")))

    val errors = chat().contentOf<StepContent.Form>("form").fields.map { it.hasError }
    assertThat(errors).containsExactly(FieldError.BiggerThanMaxValue, FieldError.LessThanMinValue, null)
    assertThat(fixture.submitForm.submissions).containsExactly()
  }

  @Test
  fun `a valid form sends every answer, an emptied answer as null`() = fixture.runPresenterTest {
    startWith(
      fixture,
      step(
        "form",
        formContent(
          field("where", FieldType.TEXT, isRequired = true, selectedOptions = listOf(option("Stockholm"))),
          field("note", FieldType.TEXT, selectedOptions = listOf(option(""))),
          field("price", FieldType.NUMBER, selectedOptions = listOf(option("1500"))),
        ),
      ),
    )

    send(ClaimChatEvent.SubmitForm(StepId("form")))
    assertThat(chat().currentContinueButtonLoading).isTrue()
    fixture.submitForm.respond(intentWithStep(step("next", informationContent())))

    val submission = fixture.submitForm.submissions.single()
    assertThat(submission.stepId).isEqualTo(StepId("form"))
    assertThat(submission.fieldsToSubmit).containsExactly(
      FieldToSubmit(FieldId("where"), listOf("Stockholm")),
      FieldToSubmit(FieldId("note"), listOf(null)),
      FieldToSubmit(FieldId("price"), listOf("1500")),
    )
    assertThat(chat().stepIds).containsExactly("form", "next")
    assertThat(chat().currentContinueButtonLoading).isFalse()
  }

  @Test
  fun `a picked date is sent as a calendar day and kept as the field's answer`() = fixture.runPresenterTest {
    val datePicker = DatePickerUiState(Locale.ENGLISH, initiallySelectedDate = LocalDate(2026, 3, 4))
    startWith(
      fixture,
      step("form", formContent(field("when", FieldType.DATE, isRequired = true, datePickerUiState = datePicker))),
    )

    send(ClaimChatEvent.SubmitForm(StepId("form")))

    assertThat(fixture.submitForm.submissions.single().fieldsToSubmit)
      .containsExactly(FieldToSubmit(FieldId("when"), listOf("2026-03-04")))
    assertThat(chat().contentOf<StepContent.Form>("form").fields.single().selectedOptions.map { it.value })
      .containsExactly("2026-03-04")
  }

  @Test
  fun `a required date with nothing picked is flagged as missing`() = fixture.runPresenterTest {
    val datePicker = DatePickerUiState(Locale.ENGLISH, initiallySelectedDate = null)
    startWith(
      fixture,
      step("form", formContent(field("when", FieldType.DATE, isRequired = true, datePickerUiState = datePicker))),
    )

    send(ClaimChatEvent.SubmitForm(StepId("form")))

    assertThat(chat().contentOf<StepContent.Form>("form").fields.single().hasError).isEqualTo(FieldError.Missing)
    assertThat(fixture.submitForm.submissions).containsExactly()
  }

  @Test
  fun `a multi select answer toggles each option on and off`() = fixture.runPresenterTest {
    startWith(fixture, step("form", formContent(field("items", FieldType.MULTI_SELECT))))

    send(ClaimChatEvent.UpdateFieldAnswer(StepId("form"), FieldId("items"), option("phone")))
    send(ClaimChatEvent.UpdateFieldAnswer(StepId("form"), FieldId("items"), option("laptop")))
    assertThat(chat().contentOf<StepContent.Form>("form").fields.single().selectedOptions.map { it.value })
      .containsExactly("phone", "laptop")

    send(ClaimChatEvent.UpdateFieldAnswer(StepId("form"), FieldId("items"), option("phone")))
    assertThat(chat().contentOf<StepContent.Form>("form").fields.single().selectedOptions.map { it.value })
      .containsExactly("laptop")
  }

  @Test
  fun `a search query shows what the backend found for that field`() = fixture.runPresenterTest {
    startWith(
      fixture,
      step(
        "form",
        formContent(
          field("model", FieldType.SEARCH, searchData = StepContent.Form.SearchData(null, "Model", "Pick a model")),
        ),
      ),
    )

    send(
      ClaimChatEvent.UpdateFormFieldSearchQuery(query = "iphon", stepId = StepId("form"), fieldId = FieldId("model")),
    )
    assertThat(chat().searchQuery).isEqualTo(SearchObject(fieldId = "model", stepId = StepId("form"), query = "iphon"))
    assertThat(fixture.formFieldSearch.searches.single())
      .isEqualTo(FakeFormFieldSearchUseCase.Search(stepId = "form", fieldId = "model", query = "iphon"))

    fixture.formFieldSearch.respond(
      Either.Right(FormFieldSearchResult(options = listOf(option("iPhone 15")), suggestedFixedQuery = "iphone")),
    )
    val searched = chat().contentOf<StepContent.Form>("form").fields.single()
    assertThat(searched.foundOptionsInSearch.map { it.value }).containsExactly("iPhone 15")
    assertThat(searched.suggestedFixedQuery).isEqualTo("iphone")

    send(ClaimChatEvent.UpdateFieldAnswer(StepId("form"), FieldId("model"), option("iPhone 15")))
    val answered = chat()
    val field = answered.contentOf<StepContent.Form>("form").fields.single()
    assertThat(field.selectedOptions.map { it.value }).containsExactly("iPhone 15")
    assertThat(field.searchData?.suggestedQuery).isEqualTo("iphon")
    assertThat(field.suggestedFixedQuery).isNull()
    assertThat(answered.searchQuery).isNull()
  }

  @Test
  fun `a failed search shows no results`() = fixture.runPresenterTest {
    startWith(fixture, step("form", formContent(field("model", FieldType.SEARCH))))

    send(
      ClaimChatEvent.UpdateFormFieldSearchQuery(query = "iphon", stepId = StepId("form"), fieldId = FieldId("model")),
    )
    fixture.formFieldSearch.respond(Either.Left(ErrorMessage()))

    assertThat(chat().contentOf<StepContent.Form>("form").fields.single().foundOptionsInSearch).containsExactly()
  }

  @Test
  fun `clearing a search drops its results`() = fixture.runPresenterTest {
    startWith(fixture, step("form", formContent(field("model", FieldType.SEARCH))))
    send(
      ClaimChatEvent.UpdateFormFieldSearchQuery(query = "iphon", stepId = StepId("form"), fieldId = FieldId("model")),
    )
    fixture.formFieldSearch.respond(Either.Right(FormFieldSearchResult(listOf(option("iPhone 15")), null)))
    assertThat(chat().contentOf<StepContent.Form>("form").fields.single().foundOptionsInSearch.size).isEqualTo(1)

    send(ClaimChatEvent.ClearQuery(StepId("form"), FieldId("model")))

    val chat = chat()
    assertThat(chat.searchQuery).isNull()
    assertThat(chat.contentOf<StepContent.Form>("form").fields.single().foundOptionsInSearch).containsExactly()
  }

  @Test
  fun `a skipped step loses its answer and the next step follows`() = fixture.runPresenterTest {
    startWith(fixture, step("pick", selectContent("phone", "bike", selectedOptionId = "bike")))

    send(ClaimChatEvent.Skip(StepId("pick")))
    assertThat(chat().currentSkipButtonLoading).isTrue()
    fixture.skipStep.respond(intentWithStep(step("next", fileUploadContent())))

    val chat = chat()
    assertThat(fixture.skipStep.skippedStepIds).containsExactly(StepId("pick"))
    assertThat(chat.currentSkipButtonLoading).isFalse()
    assertThat(chat.contentOf<StepContent.ContentSelect>("pick").selectedOptionId).isNull()
    assertThat(chat.stepIds).containsExactly("pick", "next")
  }

  @Test
  fun `a failed skip keeps the step as it was`() = fixture.runPresenterTest {
    startWith(fixture, step("pick", selectContent("phone", selectedOptionId = "phone")))

    send(ClaimChatEvent.Skip(StepId("pick")))
    fixture.skipStep.respond(Either.Left(ClaimChatErrorMessage.ConnectionError))

    val chat = chat()
    assertThat(chat.errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.ConnectionError)
    assertThat(chat.currentSkipButtonLoading).isFalse()
    assertThat(chat.contentOf<StepContent.ContentSelect>("pick").selectedOptionId).isEqualTo("phone")
  }

  @Test
  fun `regretting an answer drops it and everything after, and shows the step to answer again`() =
    fixture.runPresenterTest {
      startWith(fixture, step("first", selectContent("a", selectedOptionId = "a"), isRegrettable = true))
      send(ClaimChatEvent.SubmitSelect(StepId("first")))
      fixture.submitSelect.respond(intentWithStep(step("second", fileUploadContent())))
      assertThat(chat().stepIds).containsExactly("first", "second")

      send(ClaimChatEvent.Regret(StepId("first")))
      val regretting = chat()
      assertThat(regretting.currentContinueButtonLoading).isTrue()
      assertThat(regretting.currentSkipButtonLoading).isTrue()

      fixture.regretStep.respond(intentWithStep(step("first-again", selectContent("a", "b"))))
      val chat = chat()
      assertThat(fixture.regretStep.regrettedStepIds).containsExactly(StepId("first"))
      assertThat(chat.stepIds).containsExactly("first-again")
      assertThat(chat.stepsWithShownAnimations).containsExactly(StepId("first-again"))
      assertThat(chat.currentContinueButtonLoading).isFalse()
      assertThat(chat.currentSkipButtonLoading).isFalse()
    }

  @Test
  fun `a step that cannot be regretted is left alone`() = fixture.runPresenterTest {
    startWith(fixture, step("first", selectContent("a"), isRegrettable = false))

    send(ClaimChatEvent.Regret(StepId("first")))

    assertThat(chat().currentContinueButtonLoading).isFalse()
    assertThat(fixture.regretStep.regrettedStepIds).containsExactly()
  }

  @Test
  fun `a failed regret keeps every answer`() = fixture.runPresenterTest {
    startWith(fixture, step("first", selectContent("a"), isRegrettable = true))

    send(ClaimChatEvent.Regret(StepId("first")))
    fixture.regretStep.respond(Either.Left(ClaimChatErrorMessage.GeneralError))

    val chat = chat()
    assertThat(chat.stepIds).containsExactly("first")
    assertThat(chat.errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.GeneralError)
    assertThat(chat.currentContinueButtonLoading).isFalse()
    assertThat(chat.currentSkipButtonLoading).isFalse()
  }

  @Test
  fun `acknowledging information moves on to the next step`() = fixture.runPresenterTest {
    startWith(fixture, step("info", informationContent()))

    send(ClaimChatEvent.SubmitInformation(StepId("info")))
    assertThat(chat().currentContinueButtonLoading).isTrue()
    fixture.submitInformation.respond(intentWithStep(step("next", selectContent("a"))))

    assertThat(fixture.submitInformation.submittedStepIds).containsExactly(StepId("info"))
    assertThat(chat().stepIds).containsExactly("info", "next")
    assertThat(chat().currentContinueButtonLoading).isFalse()
  }

  @Test
  fun `information is only acknowledged on an information step`() = fixture.runPresenterTest {
    startWith(fixture, step("pick", selectContent("a")))

    send(ClaimChatEvent.SubmitInformation(StepId("pick")))

    assertThat(fixture.submitInformation.submittedStepIds).containsExactly()
    assertThat(chat().currentContinueButtonLoading).isFalse()
  }

  @Test
  fun `submitting the summary ends the chat with the created claim until its navigation is handled`() =
    fixture.runPresenterTest {
      startWith(fixture, step("summary", summaryContent()))
      val outcome = ClaimIntentOutcome.Claim("claim", Instant.fromEpochSeconds(1_800_000_000))

      send(ClaimChatEvent.SubmitClaim(StepId("summary")))
      assertThat(chat().currentContinueButtonLoading).isTrue()
      fixture.submitSummary.respond(Either.Right(intent(ClaimIntent.Next.Outcome(outcome), progress = 1f)))

      val submitted = chat()
      assertThat(submitted.outcome).isEqualTo(outcome)
      assertThat(submitted.progress).isEqualTo(1f)
      assertThat(submitted.currentContinueButtonLoading).isFalse()

      send(ClaimChatEvent.HandledOutcomeNavigation)
      assertThat(chat().outcome).isNull()
    }

  @Test
  fun `a failed summary submission keeps the member on the summary`() = fixture.runPresenterTest {
    startWith(fixture, step("summary", summaryContent()))

    send(ClaimChatEvent.SubmitClaim(StepId("summary")))
    fixture.submitSummary.respond(Either.Left(ClaimChatErrorMessage.ConnectionError))

    val chat = chat()
    assertThat(chat.outcome).isNull()
    assertThat(chat.errorSubmittingStep).isEqualTo(ClaimChatErrorMessage.ConnectionError)
    assertThat(chat.currentContinueButtonLoading).isFalse()
  }

  @Test
  fun `the confirm edit dialog opens for a step and closes again`() = fixture.runPresenterTest {
    startWith(fixture, step("pick", selectContent("a")))

    send(ClaimChatEvent.ShowConfirmEditDialog(StepId("pick")))
    assertThat(chat().showConfirmEditDialogForStep).isEqualTo(StepId("pick"))

    send(ClaimChatEvent.DismissConfirmEditDialog)
    assertThat(chat().showConfirmEditDialogForStep).isNull()
  }

  @Test
  fun `a step whose entry animation has played is remembered`() = fixture.runPresenterTest {
    startWith(fixture, step("pick", selectContent("a")))

    send(ClaimChatEvent.AddToShownAnimations(StepId("pick")))

    assertThat(chat().stepsWithShownAnimations).containsExactly(StepId("pick"))
  }
}
