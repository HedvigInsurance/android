package com.hedvig.android.feature.claim.chat

import arrow.core.Either
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.annotations.ApolloExperimental
import com.apollographql.apollo.testing.QueueTestNetworkTransport
import com.eygraber.uri.Uri
import com.hedvig.android.core.buildconstants.HedvigBuildConstants
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.fileupload.CommonFile
import com.hedvig.android.core.fileupload.FileService
import com.hedvig.android.core.fileupload.FileUploadService
import com.hedvig.android.design.system.hedvig.DatePickerUiState
import com.hedvig.android.feature.claim.chat.data.AudioRecordingManager
import com.hedvig.android.feature.claim.chat.data.AudioRecordingStepState
import com.hedvig.android.feature.claim.chat.data.ClaimChatErrorMessage
import com.hedvig.android.feature.claim.chat.data.ClaimIntent
import com.hedvig.android.feature.claim.chat.data.ClaimIntentId
import com.hedvig.android.feature.claim.chat.data.ClaimIntentStep
import com.hedvig.android.feature.claim.chat.data.FieldId
import com.hedvig.android.feature.claim.chat.data.FormFieldSearchResult
import com.hedvig.android.feature.claim.chat.data.FormFieldSearchUseCase
import com.hedvig.android.feature.claim.chat.data.FormSubmissionData
import com.hedvig.android.feature.claim.chat.data.GetClaimIntentUseCase
import com.hedvig.android.feature.claim.chat.data.InformationSeverity
import com.hedvig.android.feature.claim.chat.data.RegretStepUseCase
import com.hedvig.android.feature.claim.chat.data.ResumeClaimUseCase
import com.hedvig.android.feature.claim.chat.data.SkipStepUseCase
import com.hedvig.android.feature.claim.chat.data.StartClaimIntentUseCase
import com.hedvig.android.feature.claim.chat.data.StepContent
import com.hedvig.android.feature.claim.chat.data.StepId
import com.hedvig.android.feature.claim.chat.data.SubmitAudioRecordingUseCase
import com.hedvig.android.feature.claim.chat.data.SubmitFileUploadUseCase
import com.hedvig.android.feature.claim.chat.data.SubmitFormUseCase
import com.hedvig.android.feature.claim.chat.data.SubmitInformationUseCase
import com.hedvig.android.feature.claim.chat.data.SubmitSelectUseCase
import com.hedvig.android.feature.claim.chat.data.SubmitSummaryUseCase
import com.hedvig.android.feature.claim.chat.data.SubmitTaskUseCase
import com.hedvig.android.feature.claim.chat.data.TaskStepContent
import com.hedvig.android.feature.claim.chat.data.UploadFileUseCase
import com.hedvig.android.featureflags.flags.Feature
import com.hedvig.android.featureflags.test.FakeFeatureManager
import com.hedvig.android.language.test.FakeLanguageService
import com.hedvig.android.molecule.test.MoleculePresenterTestContext
import com.hedvig.android.molecule.test.test
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.Source
import kotlinx.io.writeString

internal typealias IntentResult = Either<ClaimChatErrorMessage, ClaimIntent>

/**
 * Builds a [ClaimChatPresenter] over fakes whose answers the test hands out one at a time, so a request
 * can be held in flight while the test looks at the state it produced.
 *
 * File submission goes through the real [SubmitFileUploadUseCase], with the file host answered by
 * [fileHost] and the GraphQL mutation by [apolloClient].
 */
@OptIn(ApolloExperimental::class)
internal class ClaimChatPresenterFixture(
  resumeClaimEnabled: Boolean = false,
) {
  val startClaimIntent = FakeStartClaimIntentUseCase()
  val resumeClaim = FakeResumeClaimUseCase()
  val getClaimIntent = FakeGetClaimIntentUseCase()
  val submitTask = FakeSubmitTaskUseCase()
  val submitAudioRecording = FakeSubmitAudioRecordingUseCase()
  val submitForm = FakeSubmitFormUseCase()
  val submitSelect = FakeSubmitSelectUseCase()
  val submitSummary = FakeSubmitSummaryUseCase()
  val skipStep = FakeSkipStepUseCase()
  val regretStep = FakeRegretStepUseCase()
  val formFieldSearch = FakeFormFieldSearchUseCase()
  val submitInformation = FakeSubmitInformationUseCase()
  val audioRecordingManager = FakeAudioRecordingManager()
  val fileService = FakeFileService()
  val fileHost = FakeFileHost()
  val apolloClient: ApolloClient = ApolloClient.Builder().networkTransport(QueueTestNetworkTransport()).build()
  private val featureManager = FakeFeatureManager(mapOf(Feature.ENABLE_CLAIM_INTENT_RESUME to resumeClaimEnabled))

  fun presenter(resumeClaim: Boolean = false, developmentFlow: Boolean = false): ClaimChatPresenter {
    return ClaimChatPresenter(
      developmentFlow = developmentFlow,
      startClaimIntentUseCase = startClaimIntent,
      getClaimIntentUseCase = getClaimIntent,
      submitTaskUseCase = submitTask,
      submitAudioRecordingUseCase = submitAudioRecording,
      submitFileUploadUseCase = SubmitFileUploadUseCase(
        apolloClient = apolloClient,
        uploadFileUseCase = UploadFileUseCase(FileUploadService(fileHost.httpClient), TestBuildConstants),
        fileService = fileService,
        languageService = FakeLanguageService(fixedLocale = Locale.ENGLISH),
      ),
      submitFormUseCase = submitForm,
      submitSelectUseCase = submitSelect,
      submitSummaryUseCase = submitSummary,
      skipStepUseCase = skipStep,
      audioRecordingManager = audioRecordingManager,
      fileService = fileService,
      regretStepUseCase = regretStep,
      formFieldSearchUseCase = formFieldSearch,
      submitInformationUseCase = submitInformation,
      resumeClaim = resumeClaim,
      resumeClaimUseCase = this.resumeClaim,
      featureManager = featureManager,
    )
  }
}

/**
 * Runs [block] against [presenter], closing the fixture's Apollo client afterwards.
 */
internal fun ClaimChatPresenterFixture.runPresenterTest(
  presenter: ClaimChatPresenter = presenter(),
  initialState: ClaimChatUiState = ClaimChatUiState.Initializing,
  block: suspend PresenterRobot.() -> Unit,
) = runTest {
  val testScope = this
  try {
    presenter.test(initialState) {
      PresenterRobot(this, testScope).block()
      cancelAndIgnoreRemainingEvents()
    }
  } finally {
    apolloClient.close()
  }
}

/**
 * Every [ClaimChatUiState.ClaimChat] holds the presenter's live steps list, which compares by identity, so two
 * states that differ only in their steps are equal. The molecule test context's `awaitItem` skips equal states,
 * so the robot instead lets all pending work run and reads the latest emission.
 */
internal class PresenterRobot(
  private val turbine: MoleculePresenterTestContext<ClaimChatEvent, ClaimChatUiState>,
  private val testScope: TestScope,
) {
  private var latest: ClaimChatUiState? = null

  fun send(event: ClaimChatEvent) = turbine.sendEvent(event)

  fun state(): ClaimChatUiState {
    testScope.runCurrent()
    val channel = turbine.asChannel()
    while (true) {
      val result = channel.tryReceive()
      if (result.isClosed) throw result.exceptionOrNull() ?: AssertionError("The presenter stopped emitting")
      latest = result.getOrNull() ?: break
    }
    return checkNotNull(latest) { "The presenter has not emitted yet" }
  }

  fun chat(): ClaimChatUiState.ClaimChat {
    val state = state()
    check(state is ClaimChatUiState.ClaimChat) { "Expected a running claim chat but was $state" }
    return state
  }

  /**
   * For work that leaves the test scheduler, such as the HTTP and GraphQL calls of a file submission,
   * which run on their clients' own dispatchers.
   */
  suspend fun awaitChat(
    description: String,
    condition: (ClaimChatUiState.ClaimChat) -> Boolean,
  ): ClaimChatUiState.ClaimChat {
    repeat(500) {
      val chat = chat()
      if (condition(chat)) return chat
      withContext(Dispatchers.Default) { delay(10.milliseconds) }
    }
    throw AssertionError("Timed out waiting until $description. The last state was ${chat()}")
  }

  /** Starts a fresh claim whose first step is [firstStep]. */
  fun startWith(fixture: ClaimChatPresenterFixture, firstStep: ClaimIntentStep): ClaimChatUiState.ClaimChat {
    state()
    fixture.startClaimIntent.respond(intentWithStep(firstStep))
    return chat()
  }
}

internal val ClaimChatUiState.ClaimChat.stepIds: List<String> get() = steps.map { it.id.value }

internal inline fun <reified T : StepContent> ClaimChatUiState.ClaimChat.contentOf(stepId: String): T {
  val content = steps.single { it.id.value == stepId }.stepContent
  check(content is T) { "Step $stepId holds $content" }
  return content
}

/**
 * A suspending call whose answers are handed out by the test, one per invocation, in order.
 */
internal class ScriptedCall<Args, Result> {
  val calls = mutableListOf<Args>()
  private val results = Channel<Result>(Channel.UNLIMITED)

  fun respond(result: Result) {
    results.trySend(result)
  }

  suspend fun invoke(args: Args): Result {
    calls += args
    return results.receive()
  }
}

internal class FakeStartClaimIntentUseCase : StartClaimIntentUseCase {
  private val call = ScriptedCall<Boolean, IntentResult>()
  val developmentFlowArguments get() = call.calls

  fun respond(result: IntentResult) = call.respond(result)

  override suspend fun invoke(developmentFlow: Boolean): IntentResult = call.invoke(developmentFlow)
}

internal class FakeResumeClaimUseCase : ResumeClaimUseCase {
  private val call = ScriptedCall<Unit, Either<ClaimChatErrorMessage, ClaimIntent?>>()
  val callCount get() = call.calls.size

  fun respond(result: Either<ClaimChatErrorMessage, ClaimIntent?>) = call.respond(result)

  override suspend fun invoke(): Either<ClaimChatErrorMessage, ClaimIntent?> = call.invoke(Unit)
}

internal class FakeGetClaimIntentUseCase : GetClaimIntentUseCase {
  val requestedIds = mutableListOf<ClaimIntentId>()
  private val results = Channel<Either<ClaimChatErrorMessage, TaskStepContent>>(Channel.UNLIMITED)

  fun emit(result: Either<ClaimChatErrorMessage, TaskStepContent>) {
    results.trySend(result)
  }

  override fun invoke(claimIntentId: ClaimIntentId): Flow<Either<ClaimChatErrorMessage, TaskStepContent>> = flow {
    requestedIds += claimIntentId
    for (result in results) emit(result)
  }
}

internal class FakeSubmitTaskUseCase : SubmitTaskUseCase {
  private val call = ScriptedCall<String, IntentResult>()
  val submittedStepIds get() = call.calls

  fun respond(result: IntentResult) = call.respond(result)

  override suspend fun invoke(stepId: String): IntentResult = call.invoke(stepId)
}

internal class FakeSubmitAudioRecordingUseCase : SubmitAudioRecordingUseCase {
  data class Submission(val stepId: StepId, val freeText: String?, val file: CommonFile?, val uploadUrl: String?)

  private val call = ScriptedCall<Submission, IntentResult>()
  val submissions get() = call.calls

  fun respond(result: IntentResult) = call.respond(result)

  override suspend fun invoke(stepId: StepId, freeText: String): IntentResult =
    call.invoke(Submission(stepId, freeText, null, null))

  override suspend fun invoke(stepId: StepId, commonFile: CommonFile, uploadUrl: String): IntentResult =
    call.invoke(Submission(stepId, null, commonFile, uploadUrl))
}

internal class FakeSubmitFormUseCase : SubmitFormUseCase {
  private val call = ScriptedCall<FormSubmissionData, IntentResult>()
  val submissions get() = call.calls

  fun respond(result: IntentResult) = call.respond(result)

  override suspend fun invoke(formData: FormSubmissionData): IntentResult = call.invoke(formData)
}

internal class FakeSubmitSelectUseCase : SubmitSelectUseCase {
  private val call = ScriptedCall<Pair<StepId, String>, IntentResult>()
  val submissions get() = call.calls

  fun respond(result: IntentResult) = call.respond(result)

  override suspend fun invoke(id: StepId, selectedId: String): IntentResult = call.invoke(id to selectedId)
}

internal class FakeSubmitSummaryUseCase : SubmitSummaryUseCase {
  private val call = ScriptedCall<StepId, IntentResult>()
  val submittedStepIds get() = call.calls

  fun respond(result: IntentResult) = call.respond(result)

  override suspend fun invoke(stepId: StepId): IntentResult = call.invoke(stepId)
}

internal class FakeSkipStepUseCase : SkipStepUseCase {
  private val call = ScriptedCall<StepId, IntentResult>()
  val skippedStepIds get() = call.calls

  fun respond(result: IntentResult) = call.respond(result)

  override suspend fun invoke(id: StepId): IntentResult = call.invoke(id)
}

internal class FakeRegretStepUseCase : RegretStepUseCase {
  private val call = ScriptedCall<StepId, IntentResult>()
  val regrettedStepIds get() = call.calls

  fun respond(result: IntentResult) = call.respond(result)

  override suspend fun invoke(id: StepId): IntentResult = call.invoke(id)
}

internal class FakeSubmitInformationUseCase : SubmitInformationUseCase {
  private val call = ScriptedCall<StepId, IntentResult>()
  val submittedStepIds get() = call.calls

  fun respond(result: IntentResult) = call.respond(result)

  override suspend fun invoke(id: StepId): IntentResult = call.invoke(id)
}

internal class FakeFormFieldSearchUseCase : FormFieldSearchUseCase {
  data class Search(val stepId: String, val fieldId: String, val query: String)

  private val call = ScriptedCall<Search, Either<ErrorMessage, FormFieldSearchResult>>()
  val searches get() = call.calls

  fun respond(result: Either<ErrorMessage, FormFieldSearchResult>) = call.respond(result)

  override suspend fun invoke(
    stepId: String,
    fieldId: String,
    query: String,
  ): Either<ErrorMessage, FormFieldSearchResult> = call.invoke(Search(stepId, fieldId, query))
}

internal class FakeAudioRecordingManager : AudioRecordingManager {
  var fileOnDisk: CommonFile? = null
  var resetCount = 0
    private set
  var reportRecordingState: ((AudioRecordingStepState.AudioRecording) -> Unit)? = null
    private set
  var reportPlaybackState: ((AudioRecordingStepState.AudioRecording.Playback) -> Unit)? = null
    private set

  override fun startRecording(onStateUpdate: (AudioRecordingStepState.AudioRecording) -> Unit) {
    reportRecordingState = onStateUpdate
  }

  override fun stopRecording(onStateUpdate: (AudioRecordingStepState.AudioRecording.Playback) -> Unit) {
    reportPlaybackState = onStateUpdate
  }

  override fun getRecordedFile(): CommonFile? = fileOnDisk

  override fun cleanup() {}

  override fun reset() {
    resetCount++
  }
}

internal class FakeFileService : FileService {
  var failToReadMetadata = false

  override fun convertToCommonFile(uri: Uri): CommonFile = FakeCommonFile(uri.toString().substringAfterLast('/'))

  override fun getFileName(uri: Uri): String? = uri.toString().substringAfterLast('/')

  override fun getMimeType(uri: Uri): String {
    if (failToReadMetadata) throw IllegalStateException("No content provider for $uri")
    return "image/jpeg"
  }

  override fun isFileSizeWithinBackendLimits(uri: Uri): Boolean = true
}

internal class FakeCommonFile(override val fileName: String) : CommonFile {
  override val mimeType: String = "image/jpeg"

  override fun source(): Source = Buffer().apply { writeString("photo of $fileName") }

  override fun getSize(): Long = -1
}

/**
 * The host files are uploaded to before the claim intent is told about them. Each upload takes the next
 * scripted answer: either the backend's id for the file, or a dropped connection.
 */
internal class FakeFileHost {
  private val answers = ArrayDeque<String?>()
  var uploadCount = 0
    private set

  fun accept(fileId: String) {
    answers.addLast(fileId)
  }

  fun dropConnection() {
    answers.addLast(null)
  }

  val httpClient = HttpClient(
    MockEngine {
      uploadCount++
      val fileId = answers.removeFirst() ?: throw IOException("Connection reset")
      respond(
        content = """{"fileIds":["$fileId"]}""",
        status = HttpStatusCode.OK,
        headers = headersOf(HttpHeaders.ContentType, "application/json"),
      )
    },
  ) {
    install(HttpTimeout)
  }
}

private object TestBuildConstants : HedvigBuildConstants {
  override val urlGraphqlOctopus = "https://octopus.test"
  override val urlBaseWeb = "https://web.test"
  override val urlOdyssey = "https://odyssey.test"
  override val urlHedvigGateway = "https://gateway.test"
  override val urlAuthService = "https://auth.test"
  override val urlBotService = "https://bot.test"
  override val urlClaimsService = "https://claims.test"
  override val deepLinkHosts = emptyList<String>()
  override val appVersionName = "1.0.0"
  override val appVersionCode = "1"
  override val appPackageId = "com.hedvig.test"
  override val isDebug = true
  override val isProduction = false
  override val buildApiVersion = 0
  override val platformName = "ANDROID"
  override val model = "Test device"
  override val userAgent = "test"
}

internal fun step(
  id: String,
  content: StepContent,
  isRegrettable: Boolean = false,
  text: String? = null,
): ClaimIntentStep = ClaimIntentStep(
  id = StepId(id),
  text = text,
  stepContent = content,
  isRegrettable = isRegrettable,
  hint = null,
)

internal fun intent(
  next: ClaimIntent.Next,
  id: String = "intent",
  progress: Float? = null,
  displayName: String? = null,
  resumable: Boolean = false,
  previousSteps: List<ClaimIntentStep> = emptyList(),
): ClaimIntent = ClaimIntent(
  id = ClaimIntentId(id),
  next = next,
  progress = progress,
  displayName = displayName,
  resumable = resumable,
  previousSteps = previousSteps,
)

internal fun intentWithStep(
  step: ClaimIntentStep,
  progress: Float? = null,
  displayName: String? = null,
  resumable: Boolean = false,
): IntentResult = Either.Right(
  intent(ClaimIntent.Next.Step(step), progress = progress, displayName = displayName, resumable = resumable),
)

internal fun selectContent(vararg optionIds: String, selectedOptionId: String? = null) = StepContent.ContentSelect(
  options = optionIds.map { StepContent.ContentSelect.Option(it, "Option $it") },
  selectedOptionId = selectedOptionId,
  style = StepContent.ContentSelectStyle.PILL,
  isSkippable = true,
)

internal fun audioContent(
  recordingState: AudioRecordingStepState = AudioRecordingStepState.AudioRecording.NotRecording,
  freeTextMinLength: Int = 10,
  isRecorderOpen: Boolean = false,
) = StepContent.AudioRecording(
  uploadUri = "/audio-upload",
  isSkippable = false,
  recordingState = recordingState,
  freeTextMinLength = freeTextMinLength,
  freeTextMaxLength = 2000,
  isRecorderOpen = isRecorderOpen,
)

internal fun fileUploadContent() = StepContent.FileUpload(
  uploadUri = "/file-upload",
  isSkippable = true,
  localFiles = emptyList(),
  remoteFiles = emptyList(),
)

internal fun taskContent(vararg descriptions: String, isCompleted: Boolean = false, failedToSubmit: Boolean = false) =
  StepContent.Task(
    descriptions = descriptions.toList(),
    isCompleted = isCompleted,
    failedToSubmit = failedToSubmit,
  )

internal fun informationContent() = StepContent.Information(
  notice = "We will call you",
  buttonTitle = "Got it",
  severity = InformationSeverity.Info,
)

internal fun summaryContent() = StepContent.Summary(
  items = emptyList(),
  audioRecordings = emptyList(),
  freeTexts = emptyList(),
  fileUploads = emptyList(),
  keyDetails = emptyList(),
  answers = emptyList(),
)

internal fun formContent(vararg fields: StepContent.Form.Field) = StepContent.Form(
  fields = fields.toList(),
  isSkippable = true,
)

internal fun field(
  id: String,
  type: StepContent.Form.FieldType?,
  isRequired: Boolean = false,
  selectedOptions: List<StepContent.Form.FieldOption> = emptyList(),
  minValue: String? = null,
  maxValue: String? = null,
  datePickerUiState: DatePickerUiState? = null,
  searchData: StepContent.Form.SearchData? = null,
) = StepContent.Form.Field(
  id = FieldId(id),
  isRequired = isRequired,
  suffix = null,
  title = "Field $id",
  defaultValues = emptyList(),
  maxValue = maxValue,
  minValue = minValue,
  type = type,
  options = emptyList(),
  selectedOptions = selectedOptions,
  datePickerUiState = datePickerUiState,
  searchData = searchData,
)

internal fun option(value: String) = StepContent.Form.FieldOption(value = value, text = value, subtitle = null)
