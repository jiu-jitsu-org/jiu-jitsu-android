package kr.bjj_oss.profile.components

import androidx.annotation.DrawableRes
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.profile.R

private enum class Pose(
    @DrawableRes val white: Int,
    @DrawableRes val blue: Int,
    @DrawableRes val purple: Int,
    @DrawableRes val brown: Int,
    @DrawableRes val black: Int,
) {
    TOP(
        R.drawable.my_style_pose_white_top,
        R.drawable.my_style_pose_blue_top,
        R.drawable.my_style_pose_purple_top,
        R.drawable.my_style_pose_brown_top,
        R.drawable.my_style_pose_black_top,
    ),
    GUARD(
        R.drawable.my_style_pose_white_guard,
        R.drawable.my_style_pose_blue_guard,
        R.drawable.my_style_pose_purple_guard,
        R.drawable.my_style_pose_brown_guard,
        R.drawable.my_style_pose_black_guard,
    ),
    TAKE_DOWNS(
        R.drawable.my_style_pose_white_takedown,
        R.drawable.my_style_pose_blue_takedown,
        R.drawable.my_style_pose_purple_takedown,
        R.drawable.my_style_pose_brown_takedown,
        R.drawable.my_style_pose_black_takedown,
    ),
    SWEEPS(
        R.drawable.my_style_pose_white_sweep,
        R.drawable.my_style_pose_blue_sweep,
        R.drawable.my_style_pose_purple_sweep,
        R.drawable.my_style_pose_brown_sweep,
        R.drawable.my_style_pose_black_sweep,
    ),
    ESCAPES(
        R.drawable.my_style_pose_white_escape,
        R.drawable.my_style_pose_blue_escape,
        R.drawable.my_style_pose_purple_escape,
        R.drawable.my_style_pose_brown_escape,
        R.drawable.my_style_pose_black_escape,
    ),
    GUARD_PASSES(
        R.drawable.my_style_pose_white_guard_pass,
        R.drawable.my_style_pose_blue_guard_pass,
        R.drawable.my_style_pose_purple_guard_pass,
        R.drawable.my_style_pose_brown_guard_pass,
        R.drawable.my_style_pose_black_guard_pass,
    ),
    ARM_LOCKS(
        R.drawable.my_style_pose_white_arm_lock,
        R.drawable.my_style_pose_blue_arm_lock,
        R.drawable.my_style_pose_purple_arm_lock,
        R.drawable.my_style_pose_brown_arm_lock,
        R.drawable.my_style_pose_black_arm_lock,
    ),
    LEG_LOCKS(
        R.drawable.my_style_pose_white_leg_lock,
        R.drawable.my_style_pose_blue_leg_lock,
        R.drawable.my_style_pose_purple_leg_lock,
        R.drawable.my_style_pose_brown_leg_lock,
        R.drawable.my_style_pose_black_leg_lock,
    ),
    CHOKES(
        R.drawable.my_style_pose_white_choke,
        R.drawable.my_style_pose_blue_choke,
        R.drawable.my_style_pose_purple_choke,
        R.drawable.my_style_pose_brown_choke,
        R.drawable.my_style_pose_black_choke,
    )
}

private val poses = Pose.entries.associateBy { it.name }

/** API 스타일 이름과 벨트로 포즈를 고른다. 벨트가 없으면 흰띠, 포즈가 없으면 기존 스타일 아이콘을 사용한다. */
@DrawableRes
internal fun favoritePose(wire: String, belt: BELT_RANK?): Int {
    val pose = poses[wire] ?: return styleIcon(wire)
    return when (belt) {
        is BELT_RANK.BLUE -> pose.blue
        is BELT_RANK.PURPLE -> pose.purple
        is BELT_RANK.BROWN -> pose.brown
        is BELT_RANK.BLACK -> pose.black
        is BELT_RANK.WHITE, null -> pose.white
    }
}
