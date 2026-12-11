package kr.bjj_oss

import android.content.pm.ActivityInfo
import kotlin.math.min

/**
 * Android 16(targetSdk 36)부터 짧은 변이 600dp 이상인 화면은 방향 요청을 무시한다.
 * 같은 기준으로 그보다 작은 폰만 세로로 고정하고(iOS와 같음), 큰 화면은 회전을 허용한다.
 */
private const val LargeScreenMinShortSideDp = 600f

/** 기기의 최대 창 크기(dp)로 MainActivity가 요청할 방향을 정한다. */
internal fun phoneLockedOrientation(maxWidthDp: Float, maxHeightDp: Float): Int =
    if (min(maxWidthDp, maxHeightDp) < LargeScreenMinShortSideDp) {
        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    } else {
        ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
