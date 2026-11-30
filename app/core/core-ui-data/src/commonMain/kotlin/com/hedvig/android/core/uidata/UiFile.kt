package com.hedvig.android.core.uidata

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class UiFile(
  val name: String,
  val localPath: String?,
  val url: String?,
  val mimeType: String,
  val id: String,
)
