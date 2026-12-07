package com.hedvig.android.feature.chat.data

import androidx.room.RoomDatabase
import arrow.core.Either
import arrow.core.Either.Left
import arrow.core.Either.Right
import arrow.core.left
import arrow.core.raise.Raise
import arrow.core.raise.either
import arrow.core.raise.ensureNotNull
import arrow.fx.coroutines.parMap
import com.apollographql.apollo.ApolloClient
import com.apollographql.cache.normalized.FetchPolicy
import com.apollographql.cache.normalized.doNotStore
import com.apollographql.cache.normalized.fetchPolicy
import com.benasher44.uuid.Uuid
import com.benasher44.uuid.uuid4
import com.eygraber.uri.Uri
import com.hedvig.android.apollo.ApolloOperationError
import com.hedvig.android.apollo.ErrorMessage
import com.hedvig.android.apollo.safeExecute
import com.hedvig.android.apollo.safeFlow
import com.hedvig.android.core.common.ErrorMessage
import com.hedvig.android.core.common.di.AppScope
import com.hedvig.android.core.fileupload.BackendFileLimitException
import com.hedvig.android.core.fileupload.FileService
import com.hedvig.android.data.chat.database.ChatDao
import com.hedvig.android.data.chat.database.ChatMessageEntity
import com.hedvig.android.data.chat.database.ChatMessageEntity.FailedToSendType.MEDIA
import com.hedvig.android.data.chat.database.ChatMessageEntity.FailedToSendType.PHOTO
import com.hedvig.android.data.chat.database.ChatMessageEntity.FailedToSendType.TEXT
import com.hedvig.android.data.chat.database.RemoteKeyDao
import com.hedvig.android.data.chat.database.RemoteKeyEntity
import com.hedvig.android.feature.chat.data.ConversationInfo.Info
import com.hedvig.android.feature.chat.model.CbmChatMessage
import com.hedvig.android.feature.chat.model.toChatMessageEntity
import com.hedvig.android.feature.chat.model.toSender
import com.hedvig.android.logger.LogPriority
import com.hedvig.android.logger.logcat
import com.hedvig.android.logger.memberData
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import octopus.ConversationInfoQuery
import octopus.ConversationQuery
import octopus.ConversationSendMessageMutation
import octopus.ConversationStartMutation
import octopus.ConversationStatusMessageQuery
import octopus.fragment.ChatMessageFileChatMessageFragment
import octopus.fragment.ChatMessageFragment
import octopus.fragment.ChatMessageTextChatMessageFragment
import octopus.type.ChatMessageDisclaimerType

internal interface CbmChatRepository {
  suspend fun createConversation(conversationId: Uuid): Either<ErrorMessage, Info>

  fun getConversationInfo(conversationId: Uuid): Flow<Either<ApolloOperationError, ConversationInfo>>

  fun bannerText(conversationId: Uuid): Flow<BannerText?>

  suspend fun chatMessages(conversationId: Uuid, pagingToken: PagingToken?): Either<Throwable, ChatMessagePageResponse>

  fun pollNewestMessages(conversationId: Uuid): Flow<String>

  suspend fun retrySendMessage(conversationId: Uuid, messageId: String): Either<MessageSendError, CbmChatMessage>

  suspend fun sendText(
    conversationId: Uuid,
    retryingMessageId: Uuid?,
    text: String,
  ): Either<MessageSendError, CbmChatMessage>

  suspend fun sendPhotos(conversationId: Uuid, uriList: List<Uri>): List<Either<MessageSendError, CbmChatMessage>>

  suspend fun sendMedia(conversationId: Uuid, uriList: List<Uri>): List<Either<MessageSendError, CbmChatMessage>>
}

@Inject
@SingleIn(AppScope::class)
internal class CbmChatRepositoryImpl(
  private val apolloClient: ApolloClient,
  private val database: RoomDatabase,
  private val chatDao: ChatDao,
  private val remoteKeyDao: RemoteKeyDao,
  private val botServiceService: BotServiceService,
  private val contentResolver: ChatContentResolver,
  private val clock: Clock,
) : CbmChatRepository {
  private val retryGuard = MessageRetryGuard()

  override suspend fun createConversation(conversationId: Uuid): Either<ErrorMessage, Info> {
    return either {
      apolloClient
        .mutation(ConversationStartMutation(conversationId.toString()))
        .safeExecute(::ErrorMessage)
        .bind()
        .conversationStart
        .toConversationInfo()
    }
  }

  override fun getConversationInfo(conversationId: Uuid): Flow<Either<ApolloOperationError, ConversationInfo>> {
    return apolloClient
      .query(ConversationInfoQuery(conversationId.toString()))
      .fetchPolicy(FetchPolicy.CacheAndNetwork)
      .safeFlow()
      .map { response ->
        response.map {
          it.conversation.toConversationInfo()
        }
      }
  }

  override fun bannerText(conversationId: Uuid): Flow<BannerText?> {
    fun ConversationStatusMessageQuery.Data.toBannerText(): BannerText? {
      return when {
        conversation == null -> {
          null
        }

        conversation.isOpen == false -> {
          BannerText.ClosedConversation
        }

        conversation.statusMessage != null -> {
          BannerText.Text(conversation.statusMessage)
        }

        else -> {
          logcat(LogPriority.INFO) { "Got unknown conversation status message:${memberData(conversation)}" }
          null
        }
      }
    }
    return flow {
      while (currentCoroutineContext().isActive) {
        emitAll(
          apolloClient
            .query(ConversationStatusMessageQuery(conversationId.toString()))
            .fetchPolicy(FetchPolicy.CacheAndNetwork)
            .safeFlow(::ErrorMessage)
            .map { result ->
              when (result) {
                is Left -> null
                is Right -> result.value.toBannerText()
              }
            },
        )
        delay(10.seconds)
      }
    }
  }

  override suspend fun chatMessages(
    conversationId: Uuid,
    pagingToken: PagingToken?,
  ): Either<Throwable, ChatMessagePageResponse> {
    return internalChatMessages(conversationId, pagingToken).mapLeft { Exception(it) }
  }

  override fun pollNewestMessages(conversationId: Uuid): Flow<String> {
    return flow {
      while (currentCoroutineContext().isActive) {
        val newerTokenOrNull = remoteKeyDao.remoteKeyForConversation(conversationId)?.newerToken?.let {
          PagingToken.NewerToken(it)
        }
        internalChatMessages(conversationId, newerTokenOrNull).fold(
          ifLeft = { errorMessage ->
            emit(errorMessage)
          },
          ifRight = { messagePageResponse ->
            database.chatTransaction {
              val existingRemoteKey =
                remoteKeyDao.remoteKeyForConversation(conversationId) ?: RemoteKeyEntity(conversationId, null, null)
              remoteKeyDao.insert(existingRemoteKey.copy(newerToken = messagePageResponse.newerToken))
              chatDao.deleteAiGenerationIndicators(conversationId)
              chatDao.insertAll(messagePageResponse.messages.map { it.toChatMessageEntity(conversationId) })
            }
          },
        )
        delay(5.seconds)
      }
    }
  }

  override suspend fun retrySendMessage(
    conversationId: Uuid,
    messageId: String,
  ): Either<MessageSendError, CbmChatMessage> {
    return retryGuard.runUnlessInFlight(messageId) {
      retrySendFailedMessage(conversationId, messageId)
    } ?: run {
      logcat { "Ignored a retry of message $messageId, which is already being sent" }
      ErrorMessage("Message is already being sent").toMessageSendError().left()
    }
  }

  private suspend fun retrySendFailedMessage(
    conversationId: Uuid,
    messageId: String,
  ): Either<MessageSendError, CbmChatMessage> {
    return either {
      val messageToRetry = chatDao.getFailedMessage(conversationId, messageId)
      ensureNotNull(messageToRetry) {
        logcat(LogPriority.ERROR) { "Tried to retry sending a message which did not exist in the database:$messageId" }
        ErrorMessage("Message not found").toMessageSendError()
      }
      return with(messageToRetry) {
        when {
          failedToSend == TEXT && text != null -> {
            sendText(conversationId, messageToRetry.id, text!!)
          }

          failedToSend == PHOTO && url != null -> {
            sendOnePhoto(conversationId, messageToRetry.id, Uri.parse(url!!))
          }

          failedToSend == MEDIA && url != null -> {
            sendOneMedia(conversationId, messageToRetry.id, Uri.parse(url!!))
          }

          else -> {
            logcat(LogPriority.ERROR) {
              "Tried to retry sending a message which had a wrong structure:${memberData(messageToRetry)}"
            }
            raise(ErrorMessage("Unknown message type").toMessageSendError())
          }
        }.onRight {
          when (failedToSend) {
            PHOTO,
            MEDIA,
            -> {
              Uri.parse(url!!).tryReleasePersistableUriPermission()
            }

            else -> {}
          }
        }
      }
    }
  }

  override suspend fun sendText(
    conversationId: Uuid,
    retryingMessageId: Uuid?,
    text: String,
  ): Either<MessageSendError, CbmChatMessage> {
    val messageId = retryingMessageId ?: uuid4()
    return sendMessage(conversationId, messageId, ConversationInput.Text(text)).onLeft { error ->
      val failedMessage = CbmChatMessage.FailedToBeSent.ChatMessageText(
        messageId.toString(),
        clock.now(),
        text,
      )
      chatDao.insert(failedMessage.toChatMessageEntity(conversationId))
    }
  }

  override suspend fun sendPhotos(
    conversationId: Uuid,
    uriList: List<Uri>,
  ): List<Either<MessageSendError, CbmChatMessage>> {
    return uriList.parMap { uri ->
      sendOnePhoto(conversationId, null, uri)
    }
  }

  override suspend fun sendMedia(
    conversationId: Uuid,
    uriList: List<Uri>,
  ): List<Either<MessageSendError, CbmChatMessage>> {
    return uriList.parMap { uri ->
      sendOneMedia(conversationId, null, uri)
    }
  }

  private suspend fun sendOneMedia(
    conversationId: Uuid,
    retryingMessageId: Uuid?,
    uri: Uri,
  ): Either<MessageSendError, CbmChatMessage> {
    val messageId = retryingMessageId ?: uuid4()
    return either {
      val uploadToken = uploadMediaToBotService(uri)
      sendMessage(conversationId, messageId, ConversationInput.File(uploadToken)).bind()
    }.onLeft { messageSendError ->
      if (messageSendError !is MessageSendError.FileTooBigError) {
        val failedMessage = CbmChatMessage.FailedToBeSent.ChatMessageMedia(
          id = messageId.toString(),
          sentAt = clock.now(),
          uri = uri,
        )
        messageSendError.handleFailedToSendMedia(failedMessage, uri, conversationId)
      }
    }
  }

  private suspend fun sendOnePhoto(
    conversationId: Uuid,
    retryingMessageId: Uuid?,
    uri: Uri,
  ): Either<MessageSendError, CbmChatMessage> {
    val messageId = retryingMessageId ?: uuid4()
    return either {
      val uploadToken = uploadPhotoToBotService(uri)
      sendMessage(conversationId, messageId, ConversationInput.File(uploadToken)).bind()
    }.onLeft { messageSendError ->
      val failedMessage = CbmChatMessage.FailedToBeSent.ChatMessagePhoto(
        messageId.toString(),
        clock.now(),
        uri,
      )
      messageSendError.handleFailedToSendMedia(failedMessage, uri, conversationId)
    }
  }

  private suspend fun MessageSendError.handleFailedToSendMedia(
    failedMessage: CbmChatMessage.FailedToBeSent,
    uri: Uri,
    conversationId: Uuid,
  ): MessageSendError {
    val permissionError = contentResolver.takePersistableReadPermission(uri)
    if (permissionError != null) {
      // Do not store the message in the DB if it fails, since we can't then reliably ask to retry sending it
      // without the persistent access permission given to us
      logcat(LogPriority.ERROR, permissionError) {
        "PersistableUriPermission: Failed to take persistable uri permission for uri:$uri"
      }
      return MessageSendError.FailedToPersistUriPermissionError(this.originalError)
    }
    chatDao.insert(failedMessage.toChatMessageEntity(conversationId))
    return this
  }

  private suspend fun sendMessage(
    conversationId: Uuid,
    messageId: Uuid,
    input: ConversationInput,
  ): Either<MessageSendError, CbmChatMessage> {
    return either {
      chatDao.insert(input.toChatMessageEntity(clock, conversationId, messageId))
      val response = apolloClient.mutation(
        ConversationSendMessageMutation(
          conversationId = conversationId.toString(),
          messageId = messageId.toString(),
          text = input.text,
          fileUploadToken = input.fileUploadToken,
        ),
      ).safeExecute(::ErrorMessage).mapLeft { message -> message.toMessageSendError() }.bind()
      val sentMessage = response.conversationSendMessage.message
      ensureNotNull(sentMessage) {
        ErrorMessage("Sent message resulted in no response from backend").toMessageSendError()
      }
      val chatMessage = response.conversationSendMessage.message.toChatMessage()
      ensureNotNull(chatMessage) {
        ErrorMessage("Unknown chat message type").toMessageSendError()
      }
      chatDao.insert(chatMessage.toChatMessageEntity(conversationId))
      chatMessage!!
    }.onLeft {
      logcat { "Failed to send message, with error message:$it" }
    }
  }

  private suspend fun internalChatMessages(
    conversationId: Uuid,
    pagingToken: PagingToken?,
  ): Either<String, ChatMessagePageResponse> {
    return either {
      val data = apolloClient.query(
        ConversationQuery(
          id = conversationId.toString(),
          newerToken = pagingToken?.newerToken,
          olderToken = pagingToken?.olderToken,
        ),
      ).doNotStore(true).fetchPolicy(FetchPolicy.NetworkOnly).safeExecute().mapLeft {
        "$it + ${it.throwable?.message}"
      }.bind()
      val isBeingGenerated = data.conversation?.responseIsBeingGenerated ?: false
      val messagePage = data.conversation?.messagePage
      ensureNotNull(messagePage) {
        "Empty message page for conversation $conversationId"
      }
      val messages = messagePage.messages.mapNotNull { it.toChatMessage() }
      val messagesWithIndicator = if (isBeingGenerated) {
        messages +
          CbmChatMessage.aiGeneratingIndicator(clock.now())
      } else {
        messages
      }
      ChatMessagePageResponse(
        messages = messagesWithIndicator,
        newerToken = messagePage.newerToken,
        olderToken = messagePage.olderToken,
      )
    }
  }

  private suspend fun Raise<MessageSendError>.uploadPhotoToBotService(uri: Uri): String {
    val filePath = uri.path
    val uploadToken = either {
      botServiceService.uploadFile(uri)
    }.mapLeft {
      logcat(LogPriority.ERROR) { "Failed to upload file with path:$filePath. Error:$it" }
      it.toMessageSendError()
    }.bind().firstOrNull()?.uploadToken
    ensureNotNull(uploadToken) { ErrorMessage("No upload token").toMessageSendError() }
    logcat { "Uploaded file with path:$filePath. UploadToken:${memberData(uploadToken)}" }
    return uploadToken
  }

  private suspend fun Raise<MessageSendError>.uploadMediaToBotService(uri: Uri): String {
    val uploadToken = either {
      botServiceService.uploadFile(uri)
    }.mapLeft {
      logcat(LogPriority.ERROR) { "Failed to upload media with uri:$uri. Error:$it" }
      it.toMessageSendError()
    }.bind().firstOrNull()?.uploadToken
    ensureNotNull(uploadToken) { ErrorMessage("No upload token").toMessageSendError() }
    logcat { "Uploaded file with uri:$uri. UploadToken:${memberData(uploadToken)}" }
    return uploadToken
  }

  private fun Uri.tryReleasePersistableUriPermission() {
    val permissionError = contentResolver.releasePersistableReadPermission(this)
    if (permissionError != null) {
      logcat(LogPriority.ERROR, permissionError) {
        "PersistableUriPermission: Failed to release persistable uri permission for uri:$this"
      }
    }
  }
}

sealed class MessageSendError(val originalError: ErrorMessage) {
  class GenericError(originalError: ErrorMessage) : MessageSendError(originalError)

  class FileTooBigError(originalError: ErrorMessage) : MessageSendError(originalError)

  class FailedToPersistUriPermissionError(originalError: ErrorMessage) : MessageSendError(originalError)
}

private fun ErrorMessage.toMessageSendError(): MessageSendError {
  return if (throwable is BackendFileLimitException) {
    MessageSendError.FileTooBigError(this)
  } else {
    MessageSendError.GenericError(this)
  }
}

sealed interface ConversationInfo {
  data object NoConversation : ConversationInfo

  data class Info(
    val conversationId: String,
    val claimInfo: ClaimInfo?,
    val createdAt: Instant,
    val isLegacy: Boolean,
  ) : ConversationInfo {
    data class ClaimInfo(
      val claimId: String,
      val claimType: String?,
    )
  }
}

private fun octopus.fragment.ConversationInfo?.toConversationInfo(): ConversationInfo {
  return this?.toConversationInfo() ?: ConversationInfo.NoConversation
}

private fun octopus.fragment.ConversationInfo.toConversationInfo(): Info {
  return Info(
    conversationId = id,
    createdAt = createdAt,
    isLegacy = isLegacy,
    claimInfo = claim?.let {
      Info.ClaimInfo(
        it.id,
        it.claimType,
      )
    },
  )
}

sealed interface BannerText {
  data object ClosedConversation : BannerText

  data class Text(
    val text: String,
  ) : BannerText
}

private sealed interface ConversationInput {
  val text: String?
    get() = (this as? Text)?.text
  val fileUploadToken: String?
    get() = (this as? File)?.fileUploadToken

  data class Text(
    override val text: String,
  ) : ConversationInput

  data class File(
    override val fileUploadToken: String,
  ) : ConversationInput
}

sealed interface PagingToken {
  val newerToken: String?
    get() = (this as? NewerToken)?.value
  val olderToken: String?
    get() = (this as? OlderToken)?.value

  data class NewerToken(
    val value: String,
  ) : PagingToken

  data class OlderToken(
    val value: String,
  ) : PagingToken
}

data class ChatMessagePageResponse(
  val messages: List<CbmChatMessage>,
  val newerToken: String?,
  val olderToken: String?,
)

private fun ChatMessageFragment.toChatMessage(): CbmChatMessage? = when (this) {
  is ChatMessageFileChatMessageFragment -> {
    CbmChatMessage.ChatMessageFile(
      id = id,
      sender = sender.toSender(),
      sentAt = sentAt,
      url = signedUrl,
      mimeType = when (mimeType) {
        "image/jpeg" -> CbmChatMessage.ChatMessageFile.MimeType.IMAGE
        "image/png" -> CbmChatMessage.ChatMessageFile.MimeType.IMAGE
        "application/pdf" -> CbmChatMessage.ChatMessageFile.MimeType.PDF
        "video/mp4" -> CbmChatMessage.ChatMessageFile.MimeType.MP4
        else -> CbmChatMessage.ChatMessageFile.MimeType.OTHER
      },
      banner = disclaimer.toBanner(),
    )
  }

  is ChatMessageTextChatMessageFragment -> {
    if (text.isGifUrl()) {
      CbmChatMessage.ChatMessageGif(
        id = id,
        sender = sender.toSender(),
        sentAt = sentAt,
        gifUrl = text,
        banner = disclaimer.toBanner(),
      )
    } else {
      CbmChatMessage.ChatMessageText(
        id = id,
        sender = sender.toSender(),
        sentAt = sentAt,
        text = text,
        banner = disclaimer.toBanner(),
        action = actions?.let { action ->
          CbmChatMessage.ChatMessageTextAction(
            title = action.title,
            url = action.url,
          )
        },
      )
    }
  }

  else -> {
    logcat(LogPriority.WARN) { "Got unknown message type, can not map message:${memberData(this)}" }
    null
  }
}

private fun ChatMessageFragment.Disclaimer?.toBanner(): CbmChatMessage.Banner? {
  if (this == null) return null
  return CbmChatMessage.Banner(
    bannerInformation = CbmChatMessage.Banner.DisplayInfo.fromTitleAndDescription(title, description) ?: return null,
    sheetInformation = CbmChatMessage.Banner.DisplayInfo.fromTitleAndDescription(detailsTitle, detailsDescription),
    style = when (type) {
      ChatMessageDisclaimerType.INFORMATION -> CbmChatMessage.Banner.Style.INFO
      ChatMessageDisclaimerType.ESCALATION -> CbmChatMessage.Banner.Style.FANCY_INFO
      ChatMessageDisclaimerType.UNKNOWN__ -> CbmChatMessage.Banner.Style.INFO
    },
  )
}

/**
 * Convert the chat input into a chat message entity which represents a message currently being sent over the network
 */
private fun ConversationInput.toChatMessageEntity(
  clock: Clock,
  conversationId: Uuid,
  messageId: Uuid,
): ChatMessageEntity {
  val sentAt = clock.now()
  return when (this) {
    is ConversationInput.File -> {
      ChatMessageEntity(
        id = messageId,
        conversationId = conversationId,
        sender = ChatMessageEntity.Sender.MEMBER,
        sentAt = sentAt,
        text = null,
        gifUrl = null,
        url = this.fileUploadToken,
        mimeType = CbmChatMessage.ChatMessageFile.MimeType.OTHER.toString(),
        failedToSend = null,
        isBeingSent = true,
        banner = null,
        action = null,
        isAiGenerationIndicator = false,
      )
    }

    is ConversationInput.Text -> {
      ChatMessageEntity(
        id = messageId,
        conversationId = conversationId,
        sender = ChatMessageEntity.Sender.MEMBER,
        sentAt = sentAt,
        text = text,
        gifUrl = null,
        url = null,
        mimeType = null,
        failedToSend = null,
        isBeingSent = true,
        banner = null,
        action = null,
        isAiGenerationIndicator = false,
      )
    }
  }
}

private fun String.isGifUrl(): Boolean {
  if (!endsWith(".gif")) return false
  return webUrlLinkMatcher.matchEntire(this) != null
}

/** Matches a whole string that is a web URL. */
internal expect val webUrlLinkMatcher: Regex
