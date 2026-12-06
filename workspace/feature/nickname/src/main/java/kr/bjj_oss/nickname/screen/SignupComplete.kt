package kr.bjj_oss.nickname.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import kr.bjj_oss.ui.theme.Typography
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airbnb.lottie.compose.*
import kotlinx.coroutines.delay
import kr.bjj_oss.nickname.R
import kr.bjj_oss.ui.components.button.PrimaryCTAButton

@Composable
internal fun SignupComplete(modifier: Modifier, padding: PaddingValues, nickname: String, goHome: () -> Unit) {
    BackHandler { }
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(500); visible = true }
    val reveal by animateFloatAsState(if (visible) 1f else 0f, tween(800), label = "welcome")
    val composition by rememberLottieComposition(LottieCompositionSpec.RawRes(R.raw.signup_confetti))
    BoxWithConstraints(modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
        contentAlignment = Alignment.TopCenter) {
        val artwork = minOf(160.dp, maxHeight * 0.30f)
        val top = minOf(169.dp, maxHeight * 0.20f)
        val gap = minOf(116.dp, maxHeight * 0.12f)
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(top))
                Box(Modifier.size(artwork)) {
                    LottieAnimation(composition, iterations = LottieConstants.IterateForever, modifier = Modifier.fillMaxSize())
                    Image(painterResource(R.drawable.signup_complete), null, Modifier.fillMaxSize().graphicsLayer {
                        alpha = reveal
                        translationY = (1 - reveal) * 40.dp.toPx()
                    })
                }
                Spacer(Modifier.height(gap))
                Column(Modifier.graphicsLayer {
                    alpha = reveal
                    translationY = (1 - reveal) * 40.dp.toPx()
                }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.signup_welcome), style = Typography.displayLarge, color = androidx.compose.ui.graphics.Color(0xff0091ff))
                    Spacer(Modifier.height(8.dp))
                    BasicText(stringResource(R.string.signup_name, nickname), maxLines = 1,
                        style = Typography.displayLarge.copy(
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface),
                        autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 30.sp))
                }
            }
            PrimaryCTAButton(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 51.dp),
                roundedCorner = 12.dp, text = stringResource(kr.bjj_oss.ui.R.string.common_go_home), onClick = goHome)
        }
    }
}
