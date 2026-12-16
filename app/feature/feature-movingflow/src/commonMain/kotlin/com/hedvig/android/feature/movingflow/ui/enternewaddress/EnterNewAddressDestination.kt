package com.hedvig.android.feature.movingflow.ui.enternewaddress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hedvig.android.design.system.hedvig.ErrorDialog
import com.hedvig.android.design.system.hedvig.HedvigButton
import com.hedvig.android.design.system.hedvig.HedvigDateTimeFormatterDefaults
import com.hedvig.android.design.system.hedvig.HedvigErrorSection
import com.hedvig.android.design.system.hedvig.HedvigFullScreenCenterAlignedProgress
import com.hedvig.android.design.system.hedvig.HedvigMultiScreenPreview
import com.hedvig.android.design.system.hedvig.HedvigPreview
import com.hedvig.android.design.system.hedvig.HedvigStepper
import com.hedvig.android.design.system.hedvig.HedvigText
import com.hedvig.android.design.system.hedvig.HedvigTextField
import com.hedvig.android.design.system.hedvig.HedvigTextFieldDefaults
import com.hedvig.android.design.system.hedvig.HedvigTheme
import com.hedvig.android.design.system.hedvig.HedvigToggle
import com.hedvig.android.design.system.hedvig.StepperDefaults.StepperSize.Medium
import com.hedvig.android.design.system.hedvig.StepperDefaults.StepperStyle.Labeled
import com.hedvig.android.design.system.hedvig.Surface
import com.hedvig.android.design.system.hedvig.ToggleDefaults.ToggleDefaultStyleSize
import com.hedvig.android.design.system.hedvig.ToggleDefaults.ToggleStyle
import com.hedvig.android.design.system.hedvig.a11y.FlowHeading
import com.hedvig.android.design.system.hedvig.a11y.accessibilityForDatePickerField
import com.hedvig.android.design.system.hedvig.clearFocusOnControlTap
import com.hedvig.android.design.system.hedvig.clearFocusOnTap
import com.hedvig.android.design.system.hedvig.datepicker.HedvigDatePicker
import com.hedvig.android.design.system.hedvig.datepicker.HedvigDatePickerImmutableState
import com.hedvig.android.design.system.hedvig.datepicker.getLocale
import com.hedvig.android.feature.movingflow.compose.ConstrainedNumberInput
import com.hedvig.android.feature.movingflow.compose.NoopValidator
import com.hedvig.android.feature.movingflow.compose.ValidatedInput
import com.hedvig.android.feature.movingflow.ui.MovingFlowTopAppBar
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressUiState.Content
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressUiState.Content.PropertyType
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressUiState.Content.PropertyType.Apartment.WithStudentOption
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressUiState.Content.SubmittingInfoFailure.NetworkFailure
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressUiState.Content.SubmittingInfoFailure.UserError
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressUiState.Loading
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressUiState.MissingOngoingMovingFlow
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressValidationError.EmptyAddress
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressValidationError.InvalidMovingDate
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressValidationError.InvalidPostalCode
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressValidationError.InvalidSquareMeters
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressValidationError.SquareMetersMissing
import com.hedvig.android.feature.movingflow.ui.enternewaddress.EnterNewAddressValidationError.SquareMetersOverLimit
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import hedvig.resources.CHANGE_ADDRESS_CO_INSURED_LABEL
import hedvig.resources.CHANGE_ADDRESS_ENTER_NEW_ADDRESS_TITLE
import hedvig.resources.CHANGE_ADDRESS_LIVING_SPACE_ERROR
import hedvig.resources.CHANGE_ADDRESS_LIVING_SPACE_OVER_LIMIT_WITH_INPUT_ERROR
import hedvig.resources.CHANGE_ADDRESS_MOVING_DATE_ERROR
import hedvig.resources.CHANGE_ADDRESS_MOVING_DATE_LABEL
import hedvig.resources.CHANGE_ADDRESS_NEW_ADDRESS_LABEL
import hedvig.resources.CHANGE_ADDRESS_NEW_LIVING_SPACE_LABEL
import hedvig.resources.CHANGE_ADDRESS_NEW_POSTAL_CODE_LABEL
import hedvig.resources.CHANGE_ADDRESS_ONLY_YOU
import hedvig.resources.CHANGE_ADDRESS_POSTAL_CODE_ERROR
import hedvig.resources.CHANGE_ADDRESS_SIZE_SUFFIX
import hedvig.resources.CHANGE_ADDRESS_STREET_ERROR
import hedvig.resources.CHANGE_ADDRESS_STUDENT_LABEL
import hedvig.resources.CHANGE_ADDRESS_YOU_PLUS
import hedvig.resources.GENERAL_ERROR_BODY
import hedvig.resources.GENERAL_INVALID_INPUT
import hedvig.resources.GENERAL_RETRY
import hedvig.resources.Res
import hedvig.resources.app_info_submit_bug_go_back
import hedvig.resources.general_continue_button
import hedvig.resources.insurance_details_change_address_button
import hedvig.resources.open_chat
import hedvig.resources.something_went_wrong
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun EnterNewAddressDestination(
  viewModel: EnterNewAddressViewModel,
  navigateUp: () -> Unit,
  popBackstack: () -> Unit,
  exitFlow: () -> Unit,
  goToChat: () -> Unit,
) {
  val uiState = viewModel.uiState.collectAsStateWithLifecycle().value
  EnterNewAddressScreen(
    uiState = uiState,
    navigateUp = navigateUp,
    popBackstack = popBackstack,
    exitFlow = exitFlow,
    goToChat = goToChat,
    submitInput = { viewModel.emit(EnterNewAddressEvent.Submit) },
    dismissSubmissionError = { viewModel.emit(EnterNewAddressEvent.DismissSubmissionError) },
  )
}

@Composable
private fun EnterNewAddressScreen(
  uiState: EnterNewAddressUiState,
  navigateUp: () -> Unit,
  popBackstack: () -> Unit,
  exitFlow: () -> Unit,
  goToChat: () -> Unit,
  submitInput: () -> Unit,
  dismissSubmissionError: () -> Unit,
) {
  Surface(color = HedvigTheme.colorScheme.backgroundPrimary) {
    Column {
      MovingFlowTopAppBar(navigateUp = navigateUp, exitFlow = exitFlow)
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        propagateMinConstraints = true,
      ) {
        when (uiState) {
          Loading -> HedvigFullScreenCenterAlignedProgress()

          MissingOngoingMovingFlow -> HedvigErrorSection(
            onButtonClick = popBackstack,
            subTitle = null,
            buttonText = stringResource(Res.string.app_info_submit_bug_go_back),
          )

          is Content -> EnterNewAddressScreen(
            uiState = uiState,
            submitInput = submitInput,
            dismissSubmissionError = dismissSubmissionError,
            goToChat = goToChat,
          )
        }
      }
    }
  }
}

@Composable
private fun EnterNewAddressScreen(
  uiState: Content,
  submitInput: () -> Unit,
  dismissSubmissionError: () -> Unit,
  goToChat: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (uiState.submittingInfoFailure != null) {
    ErrorDialog(
      title = stringResource(Res.string.something_went_wrong),
      message = when (uiState.submittingInfoFailure) {
        NetworkFailure -> stringResource(Res.string.GENERAL_ERROR_BODY)
        is UserError -> uiState.submittingInfoFailure.message
      },
      buttonText = when (uiState.submittingInfoFailure) {
        NetworkFailure -> stringResource(Res.string.GENERAL_RETRY)
        is UserError -> stringResource(Res.string.open_chat)
      },
      onButtonClick = {
        val failure = uiState.submittingInfoFailure
        dismissSubmissionError()
        if (failure is UserError) goToChat()
      },
      onDismiss = dismissSubmissionError,
    )
  }
  Column(
    modifier
      .clearFocusOnTap()
      .padding(horizontal = 16.dp),
  ) {
    FlowHeading(
      stringResource(Res.string.insurance_details_change_address_button),
      stringResource(Res.string.CHANGE_ADDRESS_ENTER_NEW_ADDRESS_TITLE),
    )
    Spacer(Modifier.weight(1f))
    Spacer(Modifier.height(8.dp))
    Column(Modifier.verticalScroll(rememberScrollState())) {
      Spacer(Modifier.height(8.dp))
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HedvigTextField(
          text = uiState.address.value ?: "",
          onValueChange = {
            uiState.address.updateValue(it)
          },
          labelText = stringResource(Res.string.CHANGE_ADDRESS_NEW_ADDRESS_LABEL),
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Next,
          ),
          textFieldSize = HedvigTextFieldDefaults.TextFieldSize.Medium,
          errorState = when (val validationError = uiState.address.validationError) {
            null -> HedvigTextFieldDefaults.ErrorState.NoError
            else -> HedvigTextFieldDefaults.ErrorState.Error.WithMessage(validationError.string())
          },
          enabled = !uiState.shouldDisableInput,
        )
        HedvigTextField(
          text = uiState.postalCode.value ?: "",
          onValueChange = onValueChange@{
            if (it.isEmpty()) {
              uiState.postalCode.updateValue(null)
            } else if (it.all(Char::isDigit)) {
              uiState.postalCode.updateValue(it)
            } else {
              val withoutWhitespaces = it.filterNot(Char::isWhitespace)
              if (withoutWhitespaces.all(Char::isDigit)) {
                uiState.postalCode.updateValue(withoutWhitespaces)
              }
            }
          },
          labelText = stringResource(Res.string.CHANGE_ADDRESS_NEW_POSTAL_CODE_LABEL),
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Next,
          ),
          textFieldSize = HedvigTextFieldDefaults.TextFieldSize.Medium,
          errorState = when (val validationError = uiState.postalCode.validationError) {
            null -> HedvigTextFieldDefaults.ErrorState.NoError
            else -> HedvigTextFieldDefaults.ErrorState.Error.WithMessage(validationError.string())
          },
          enabled = !uiState.shouldDisableInput,
        )
        HedvigTextField(
          text = uiState.squareMeters.value?.toString() ?: "",
          onValueChange = onValueChange@{
            if (it.isEmpty()) {
              uiState.squareMeters.updateValue(null)
            } else {
              val number = it.toIntOrNull()
              if (number != null) {
                uiState.squareMeters.updateValue(number)
              }
            }
          },
          labelText = stringResource(Res.string.CHANGE_ADDRESS_NEW_LIVING_SPACE_LABEL),
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Next,
          ),
          textFieldSize = HedvigTextFieldDefaults.TextFieldSize.Medium,
          errorState = when (val validationError = uiState.squareMeters.validationError) {
            null -> HedvigTextFieldDefaults.ErrorState.NoError
            else -> HedvigTextFieldDefaults.ErrorState.Error.WithMessage(validationError.string())
          },
          suffix = {
            HedvigText(
              text = stringResource(Res.string.CHANGE_ADDRESS_SIZE_SUFFIX),
              color = HedvigTheme.colorScheme.textSecondary,
            )
          },
          enabled = !uiState.shouldDisableInput,
        )
        HedvigStepper(
          text = when (val numberCoInsured = uiState.numberCoInsured.value) {
            0 -> stringResource(Res.string.CHANGE_ADDRESS_ONLY_YOU)
            else -> stringResource(Res.string.CHANGE_ADDRESS_YOU_PLUS, numberCoInsured)
          },
          stepperSize = Medium,
          stepperStyle = Labeled(stringResource(Res.string.CHANGE_ADDRESS_CO_INSURED_LABEL)),
          onMinusClick = { uiState.numberCoInsured.updateValue(uiState.numberCoInsured.value - 1) },
          onPlusClick = { uiState.numberCoInsured.updateValue(uiState.numberCoInsured.value + 1) },
          isPlusEnabled = !uiState.isLoadingNextStep && uiState.numberCoInsured.canIncrement,
          isMinusEnabled = !uiState.isLoadingNextStep && uiState.numberCoInsured.canDecrement,
          modifier = Modifier.clearFocusOnControlTap(),
        )
        DatePickerField(uiState.movingDate, uiState.allowedMovingDateRange, uiState.shouldDisableInput)
        if (uiState.propertyType is WithStudentOption) {
          HedvigToggle(
            labelText = stringResource(Res.string.CHANGE_ADDRESS_STUDENT_LABEL),
            turnedOn = uiState.propertyType.isStudentSelected,
            onClick = { uiState.propertyType.selectedIsStudent.updateValue(it) },
            enabled = !uiState.shouldDisableInput,
            toggleStyle = ToggleStyle.Default(ToggleDefaultStyleSize.Medium),
            modifier = Modifier.clearFocusOnControlTap(),
          )
        }
      }
      Spacer(Modifier.height(16.dp))
      HedvigButton(
        onClick = submitInput,
        text = stringResource(Res.string.general_continue_button),
        enabled = !uiState.shouldDisableInput,
        isLoading = uiState.isLoadingNextStep,
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(Modifier.height(16.dp))
      Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
    }
  }
}

@Composable
private fun DatePickerField(
  input: ValidatedInput<LocalDate?, LocalDate, EnterNewAddressValidationError>,
  allowedMovingDateRange: ClosedRange<LocalDate>,
  shouldDisableInput: Boolean,
  modifier: Modifier = Modifier,
) {
  var showDatePicker by rememberSaveable { mutableStateOf(false) }
  val selectedDateMillis = input.value?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds()
  HedvigDatePicker(
    isVisible = showDatePicker,
    datePickerState = HedvigDatePickerImmutableState(
      selectedDateMillis = selectedDateMillis,
      displayedMonthMillis = selectedDateMillis,
      yearRange = IntRange(
        start = allowedMovingDateRange.start.year,
        endInclusive = allowedMovingDateRange.endInclusive.year,
      ),
      minDateInMillis = allowedMovingDateRange.start.atStartOfDayIn(TimeZone.UTC)
        .toEpochMilliseconds(),
      maxDateInMillis = allowedMovingDateRange.endInclusive.atStartOfDayIn(TimeZone.UTC)
        .toEpochMilliseconds(),
      locale = getLocale(),
    ),
    onDismissRequest = { showDatePicker = false },
    onConfirmRequest = { showDatePicker = false },
    onSelectedDateChanged = {
      if (it != null) {
        input.updateValue(Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date)
      }
    },
  )
  val locale = getLocale()
  val rememberHedvigDateTimeFormatter = remember(locale) {
    HedvigDateTimeFormatterDefaults.dateMonthAndYear(locale)
  }
  val text = input.value?.let { localDate ->
    rememberHedvigDateTimeFormatter.format(localDate)
  }
  val label = stringResource(Res.string.CHANGE_ADDRESS_MOVING_DATE_LABEL)
  val errorText = input.validationError?.string()
  val focusManager = LocalFocusManager.current
  val onClick = {
    focusManager.clearFocus()
    showDatePicker = true
  }
  // Workaround to get the layout of the hedvigTextField, without the functionality of it. Perhaps room for another
  //  component here
  Box(
    modifier.accessibilityForDatePickerField(
      labelText = label,
      selectedDate = text,
      isEnabled = !shouldDisableInput,
      onClick = onClick,
      errorText = errorText,
    ),
  ) {
    HedvigTextField(
      text = text ?: "",
      onValueChange = {},
      readOnly = true,
      enabled = !shouldDisableInput,
      labelText = label,
      textFieldSize = HedvigTextFieldDefaults.TextFieldSize.Medium,
      trailingContent = {},
      errorState = if (errorText != null) {
        HedvigTextFieldDefaults.ErrorState.Error.WithMessage(errorText)
      } else {
        HedvigTextFieldDefaults.ErrorState.NoError
      },
    )
    Box(
      Modifier
        .matchParentSize()
        .clip(HedvigTheme.shapes.cornerLarge)
        .clearFocusOnControlTap()
        .clickable(enabled = !shouldDisableInput, onClick = onClick),
    )
  }
}

@Composable
private fun EnterNewAddressValidationError.string(): String {
  return when (this) {
    EmptyAddress -> {
      stringResource(Res.string.CHANGE_ADDRESS_STREET_ERROR)
    }

    is InvalidMovingDate -> {
      when (this) {
        is InvalidMovingDate.InvalidChoice -> {
          LaunchedEffect(Unit) {
            logcat(LogPriority.ERROR) {
              "Tried to submit with invalid moving date, allowed range:$allowedMovingDateRange"
            }
          }
          stringResource(Res.string.GENERAL_INVALID_INPUT)
        }

        is InvalidMovingDate.MustSelectDate -> {
          stringResource(Res.string.CHANGE_ADDRESS_MOVING_DATE_ERROR)
        }
      }
    }

    is InvalidPostalCode -> {
      when (this) {
        InvalidPostalCode.InvalidLength -> {
          stringResource(Res.string.GENERAL_INVALID_INPUT)
        }

        InvalidPostalCode.MustBeOnlyDigits -> {
          stringResource(Res.string.GENERAL_INVALID_INPUT)
        }

        InvalidPostalCode.Missing -> {
          stringResource(Res.string.CHANGE_ADDRESS_POSTAL_CODE_ERROR)
        }
      }
    }

    is InvalidSquareMeters -> {
      stringResource(Res.string.GENERAL_INVALID_INPUT)
    }

    SquareMetersMissing -> {
      stringResource(Res.string.CHANGE_ADDRESS_LIVING_SPACE_ERROR)
    }

    is SquareMetersOverLimit -> {
      stringResource(
        Res.string.CHANGE_ADDRESS_LIVING_SPACE_OVER_LIMIT_WITH_INPUT_ERROR,
        maxSquareMeters,
        stringResource(Res.string.CHANGE_ADDRESS_SIZE_SUFFIX),
      )
    }
  }
}

@HedvigMultiScreenPreview
@Composable
fun PreviewEnterNewAddressScreen() {
  EnterNewAddressScreen(
    uiState = Content(
      moveFromAddressId = "moveFromAddressId",
      movingDate = ValidatedInput(
        Clock.System.now().toLocalDateTime(TimeZone.UTC).date,
        NoopValidator(),
      ),
      allowedMovingDateRange = LocalDate(2023, 1, 1)..LocalDate(2100, 1, 1),
      address = ValidatedInput<String?, String, EnterNewAddressValidationError>("address", NoopValidator()),
      postalCode = ValidatedInput("postalCode", NoopValidator()),
      squareMeters = ValidatedInput(0, NoopValidator()),
      numberCoInsured = ConstrainedNumberInput(1, 0..5),
      propertyType = PropertyType.House,
      submittingInfoFailure = null,
      isLoadingNextStep = false,
    ),
    submitInput = {},
    dismissSubmissionError = {},
    goToChat = {},
  )
}

@HedvigPreview
@Composable
fun PreviewEnterNewAddressScreenFailure() {
  EnterNewAddressScreen(
    uiState = MissingOngoingMovingFlow,
    {},
    {},
    {},
    {},
    {},
    {},
  )
}
