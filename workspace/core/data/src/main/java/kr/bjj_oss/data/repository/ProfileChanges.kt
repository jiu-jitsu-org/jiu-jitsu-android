package kr.bjj_oss.data.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kr.bjj_oss.model.ProfileChange

@Singleton
class ProfileChanges @Inject constructor() {
    private val changes = MutableSharedFlow<ProfileChange>()
    val events = changes.asSharedFlow()

    suspend fun competitionSaved(id: Int) = publish(ProfileChange.CompetitionSaved(id))

    internal suspend fun publish(change: ProfileChange) = changes.emit(change)
}
