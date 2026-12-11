package kr.bjj_oss.ui.update

import kr.bjj_oss.data.repository.AnalyticsRepository

/** `app_update_prompt.update_type` (iOS `AnalyticsEvent.UpdateType`). */
internal enum class UpdatePromptType(val value: String) { Force("force"), Optional("optional") }

/** `action`: view · update · later, `from`: launch · resume — iOS와 같은 값. 두 안내가 같은 키를 쓰게 한 곳에 둔다. */
internal fun AnalyticsRepository.recordUpdatePrompt(type: UpdatePromptType, action: String, from: String) =
    record("app_update_prompt", mapOf("update_type" to type.value, "action" to action, "from" to from))
