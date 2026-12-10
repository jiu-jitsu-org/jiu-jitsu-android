package kr.bjj_oss.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import kr.bjj_oss.data.repository.UserRepository

/** 자동 로그인 직후에만 실행한다. 게스트 진입과 일반 탭 이동에는 조회를 추가하지 않는다. */
@HiltViewModel
class StartupProfileViewModel @Inject constructor(
    private val users: UserRepository,
) : ViewModel() {
    fun refresh() {
        viewModelScope.launch { users.refreshCachedProfile() }
    }
}
