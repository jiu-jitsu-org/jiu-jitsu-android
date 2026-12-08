package kr.bjj_oss.profile.components.style

import androidx.compose.ui.graphics.Color
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.profile.R

internal enum class VelvetBelt(val stage: Int, val edge: Color, val glow: Color) {
    WHITE(R.drawable.profile_velvet_stage_white, Color(0xFFE4E6EE), Color(0xFFD9E2FF)),
    BLUE(R.drawable.profile_velvet_stage_blue, Color(0xFF2F6BFF), Color(0xFF4A86FF)),
    PURPLE(R.drawable.profile_velvet_stage_purple, Color(0xFF8A4DFF), Color(0xFFB07BFF)),
    BROWN(R.drawable.profile_velvet_stage_brown, Color(0xFFA5602F), Color(0xFFE09A5C)),
    BLACK(R.drawable.profile_velvet_stage_black, Color(0xFFD7192E), Color(0xFFFF3B4E)),
}

internal fun velvetBelt(rank: BELT_RANK?) = when (rank) {
    is BELT_RANK.BLUE -> VelvetBelt.BLUE
    is BELT_RANK.PURPLE -> VelvetBelt.PURPLE
    is BELT_RANK.BROWN -> VelvetBelt.BROWN
    is BELT_RANK.BLACK -> VelvetBelt.BLACK
    else -> VelvetBelt.WHITE
}

// enum 순서는 iOS의 CaseIterable 선택 줄 순서와 같다.
internal enum class VelvetStyle(val page: Int, val shortTitle: Int, val description: Int,
    val characterBounds: FloatArray, private vararg val images: Int) {
    TOP(0, R.string.profile_style_mini_top, R.string.profile_style_top_info,
        floatArrayOf(0.045f, 0.276f, 0.955f, 0.724f),
        R.drawable.profile_velvet_card_white_top,
        R.drawable.profile_velvet_card_blue_top,
        R.drawable.profile_velvet_card_purple_top,
        R.drawable.profile_velvet_card_brown_top,
        R.drawable.profile_velvet_card_black_top,
    ),
    GUARD(0, R.string.profile_style_mini_guard, R.string.profile_style_position_info,
        floatArrayOf(0.045f, 0.276f, 0.955f, 0.724f),
        R.drawable.profile_velvet_card_white_guard,
        R.drawable.profile_velvet_card_blue_guard,
        R.drawable.profile_velvet_card_purple_guard,
        R.drawable.profile_velvet_card_brown_guard,
        R.drawable.profile_velvet_card_black_guard,
    ),
    GUARD_PASSES(1, R.string.profile_style_mini_pass, R.string.profile_style_pass_info,
        floatArrayOf(0.106f, 0.238f, 0.898f, 0.823f),
        R.drawable.profile_velvet_card_white_guard_pass,
        R.drawable.profile_velvet_card_blue_guard_pass,
        R.drawable.profile_velvet_card_purple_guard_pass,
        R.drawable.profile_velvet_card_brown_guard_pass,
        R.drawable.profile_velvet_card_black_guard_pass,
    ),
    SWEEPS(1, R.string.profile_style_mini_sweep, R.string.profile_style_sweep_info,
        floatArrayOf(0.151f, 0.239f, 0.849f, 0.849f),
        R.drawable.profile_velvet_card_white_sweep,
        R.drawable.profile_velvet_card_blue_sweep,
        R.drawable.profile_velvet_card_purple_sweep,
        R.drawable.profile_velvet_card_brown_sweep,
        R.drawable.profile_velvet_card_black_sweep,
    ),
    TAKE_DOWNS(1, R.string.profile_style_mini_takedown, R.string.profile_style_takedown_info,
        floatArrayOf(0.151f, 0.306f, 0.849f, 0.849f),
        R.drawable.profile_velvet_card_white_takedown,
        R.drawable.profile_velvet_card_blue_takedown,
        R.drawable.profile_velvet_card_purple_takedown,
        R.drawable.profile_velvet_card_brown_takedown,
        R.drawable.profile_velvet_card_black_takedown,
    ),
    ESCAPES(1, R.string.profile_style_mini_escape, R.string.profile_style_escape_info,
        floatArrayOf(0.068f, 0.244f, 0.918f, 0.789f),
        R.drawable.profile_velvet_card_white_escape,
        R.drawable.profile_velvet_card_blue_escape,
        R.drawable.profile_velvet_card_purple_escape,
        R.drawable.profile_velvet_card_brown_escape,
        R.drawable.profile_velvet_card_black_escape,
    ),
    CHOKES(2, R.string.profile_style_mini_choke, R.string.profile_style_choke_info,
        floatArrayOf(0.137f, 0.302f, 0.861f, 0.811f),
        R.drawable.profile_velvet_card_white_choke,
        R.drawable.profile_velvet_card_blue_choke,
        R.drawable.profile_velvet_card_purple_choke,
        R.drawable.profile_velvet_card_brown_choke,
        R.drawable.profile_velvet_card_black_choke,
    ),
    ARM_LOCKS(2, R.string.profile_style_mini_arm, R.string.profile_style_arm_info,
        floatArrayOf(0.074f, 0.252f, 0.826f, 0.968f),
        R.drawable.profile_velvet_card_white_arm_lock,
        R.drawable.profile_velvet_card_blue_arm_lock,
        R.drawable.profile_velvet_card_purple_arm_lock,
        R.drawable.profile_velvet_card_brown_arm_lock,
        R.drawable.profile_velvet_card_black_arm_lock,
    ),
    LEG_LOCKS(2, R.string.profile_style_mini_leg, R.string.profile_style_leg_info,
        floatArrayOf(0.127f, 0.292f, 0.907f, 0.855f),
        R.drawable.profile_velvet_card_white_leg_lock,
        R.drawable.profile_velvet_card_blue_leg_lock,
        R.drawable.profile_velvet_card_purple_leg_lock,
        R.drawable.profile_velvet_card_brown_leg_lock,
        R.drawable.profile_velvet_card_black_leg_lock,
    );

    fun artwork(belt: VelvetBelt) = images[belt.ordinal]
}
