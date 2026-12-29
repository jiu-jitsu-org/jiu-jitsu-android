package kr.bjj_oss.profile.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kr.bjj_oss.model.BELT_RANK
import kr.bjj_oss.model.toBeltRank
import kr.bjj_oss.model.BELT_STRIPE
import kr.bjj_oss.model.toBeltStripe

private val rankSaver = Saver<BELT_RANK, String>(save = { it.name }, restore = { it.toBeltRank() })
private val stripeSaver = Saver<BELT_STRIPE, String>(save = { it.name }, restore = { it.toBeltStripe() })

@Composable
fun BeltPickerSheet(
    rank: BELT_RANK?,
    stripe: BELT_STRIPE?,
    showTitle: Boolean = true,
    onConfirm: (BELT_RANK, BELT_STRIPE) -> Unit,
) {
    var selectedRank by rememberSaveable(stateSaver = rankSaver) { mutableStateOf(rank ?: BELT_RANK.WHITE()) }
    var selectedStripe by rememberSaveable(stateSaver = stripeSaver) { mutableStateOf(stripe ?: BELT_STRIPE.STRIPE_0()) }
    BeltRankPickerContent(
        showTitle = showTitle,
        rank = selectedRank,
        stripe = selectedStripe,
        onRankChange = { selectedRank = it },
        onStripeChange = { selectedStripe = it },
        onConfirm = { onConfirm(selectedRank, selectedStripe) },
    )
}
