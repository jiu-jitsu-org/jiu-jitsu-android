package kr.bjj_oss.data.repository

import kr.bjj_oss.model.AppResult

/** Authentication boundary used by login presentation code. */
interface SnsLoginRepository {
    /** Credentials stay in the session store. Only the next UI action crosses this boundary. */
    sealed interface Outcome {
        data object SignupRequired : Outcome
        data class SignedIn(val restored: Boolean) : Outcome
    }

    suspend fun login(
        snsProvider: String,
        token: String,
    ): AppResult<Outcome>
}
