package kr.bjj_oss.data.repository

import kr.bjj_oss.model.AppResult
import kr.bjj_oss.model.PublicProfile

interface PublicProfileRepository {
    suspend fun get(userId: Int): AppResult<PublicProfile>
    suspend fun report(userId: Int, reason: String, detail: String?): AppResult<Unit>
    suspend fun setBlocked(userId: Int, blocked: Boolean): AppResult<Boolean>
}
