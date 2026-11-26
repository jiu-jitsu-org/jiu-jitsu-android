package kr.bjj_oss.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp

/**
 * 도크/원형 버튼이 공유하는 유리 재질 값. 운영 중 색/강도를 바꿀 때는 여기만 조정한다.
 * iOS 시스템 Liquid Glass의 내부 수치가 아닌, 동일한 인상을 위한 Android 재질 설정이다.
 * 배경만 처리하므로 아이콘/라벨/선택 캡슐의 선명도와 탭 상태에는 관여하지 않는다.
 */
private object DockGlassMaterial {
    val blurRadius = 12.dp
    val lensWidth = 10.dp
    val refraction = 5.dp
    val dispersion = 0.45.dp
    val shadow = 10.dp
    const val tintAlpha = 0.24f
    const val blurOnlyTintAlpha = 0.52f
    const val legacyTintAlpha = 0.90f
}

/** clip 전에 적용해야 외곽 그림자가 잘리지 않는다. 실제 클릭/접근성 영역은 기존 캡슐이다. */
internal fun Modifier.dockGlassShadow(): Modifier = shadow(
    elevation = DockGlassMaterial.shadow,
    shape = CircleShape,
    clip = false,
    ambientColor = Color.Black.copy(alpha = 0.10f),
    spotColor = Color.Black.copy(alpha = 0.14f),
)

/**
 * 유리 합성 순서: 실제 배경 → 블러/가장자리 굴절 → 옅은 틴트 → 광택/안쪽 테두리.
 * API33+는 AGSL 렌즈, API31/32는 실제 배경 블러, API26~30은 읽기 쉬운 광택 surface다.
 * backdrop에는 app이 준비한 네이티브 layer만 들어온다. null은 배경 추출이 없는 화면의
 * 기본 반투명 재질을 뜻한다. 홈 WebView는 자체 렌더 경로를 사용하며 이 효과에 재생하지 않는다.
 */
@Composable
internal fun DockGlassSurface(backdrop: GraphicsLayer?, modifier: Modifier = Modifier) {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val lens = if (backdrop != null && Build.VERSION.SDK_INT >= 33) remember { GlassLens() } else null
    Box(modifier.onGloballyPositioned { origin = it.positionInRoot() }) {
        if (backdrop != null && Build.VERSION.SDK_INT >= 31) Box(
            Modifier.matchParentSize().graphicsLayer {
                val blur = DockGlassMaterial.blurRadius.toPx()
                renderEffect = if (Build.VERSION.SDK_INT >= 33 && lens != null) {
                    lens.effect(size.width, size.height, blur,
                        DockGlassMaterial.lensWidth.toPx(), DockGlassMaterial.refraction.toPx(),
                        DockGlassMaterial.dispersion.toPx())
                } else BlurEffect(blur, blur)
            }.drawBehind { translate(-origin.x, -origin.y) { drawLayer(backdrop) } },
        )
        Box(Modifier.matchParentSize()
            // 렌즈 경로는 기존 68% 흰색 면을 24%로 낮춰 뒤 콘텐츠가 남게 한다.
            // 밝기 보정 셰이더가 없는 API31/32는 더 진한 틴트로 라벨 가독성을 보완한다.
            .background(Color.White.copy(alpha = when {
                backdrop == null -> DockGlassMaterial.legacyTintAlpha
                Build.VERSION.SDK_INT >= 33 -> DockGlassMaterial.tintAlpha
                Build.VERSION.SDK_INT >= 31 -> DockGlassMaterial.blurOnlyTintAlpha
                else -> DockGlassMaterial.legacyTintAlpha
            }))
            .drawWithCache {
                val radius = CornerRadius(size.minDimension / 2f)
                // 일정한 흰 선 대신 입사광 방향에 따른 밝은 림/그늘을 교차시켜 두께를 표현한다.
                val edge = Brush.linearGradient(
                    0f to Color.White.copy(alpha = .95f),
                    .28f to Color.White.copy(alpha = .38f),
                    .55f to Color(0xFF7D8791).copy(alpha = .18f),
                    .78f to Color.White.copy(alpha = .72f),
                    1f to Color.White.copy(alpha = .88f),
                    start = Offset.Zero, end = Offset(size.width, size.height),
                )
                val sheen = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = .28f),
                    .42f to Color.White.copy(alpha = .03f),
                    1f to Color.White.copy(alpha = .12f),
                )
                val stroke = .75.dp.toPx()
                val inset = 1.25.dp.toPx()
                onDrawBehind {
                    drawRoundRect(sheen, cornerRadius = radius)
                    drawRoundRect(edge, cornerRadius = radius, style = Stroke(stroke))
                    // 안쪽 두 번째 반사는 액션 수/폭이 변해도 현재 bounds를 따라간다.
                    drawRoundRect(Color.White.copy(alpha = .22f), topLeft = Offset(inset, inset),
                        size = Size((size.width - inset * 2).coerceAtLeast(0f), (size.height - inset * 2).coerceAtLeast(0f)),
                        cornerRadius = CornerRadius((radius.x - inset).coerceAtLeast(0f)), style = Stroke(.5.dp.toPx()))
                }
            })
    }
}

/** API33 전용 구현을 격리해 구버전에서는 RuntimeShader를 생성/호출하지 않는다. */
@RequiresApi(33)
private class GlassLens {
    private val shader = RuntimeShader("""
        uniform shader contents;
        uniform float2 resolution;
        uniform float lensWidth;
        uniform float bend;
        uniform float dispersion;

        half4 main(float2 p) {
            // 가장 가까운 캡슐 중심선에서 법선을 구한다. 원형 버튼도 같은 수식으로 처리된다.
            float2 halfSize = resolution * 0.5;
            float radius = min(halfSize.x, halfSize.y);
            float2 local = p - halfSize;
            float centerSpan = max(halfSize.x - radius, 0.0);
            float2 center = float2(clamp(local.x, -centerSpan, centerSpan), 0.0);
            float2 radial = local - center;
            float distance = length(radial);
            float2 normal = radial / max(distance, 0.001);
            float edge = smoothstep(max(radius - lensWidth, 0.0), radius, distance);

            // 가운데는 그대로, 가장자리에서만 배경을 안쪽으로 굽힌다. 약한 RGB 분산은
            // 굴절 림에만 적용해 전체 배경이 무지개색으로 변하는 현상을 막는다.
            float2 samplePoint = p - normal * bend * edge * edge;
            float2 fringe = normal * dispersion * edge;
            float3 color = float3(contents.eval(samplePoint + fringe).r,
                                  contents.eval(samplePoint).g,
                                  contents.eval(samplePoint - fringe).b);
            float luminance = dot(color, float3(0.2126, 0.7152, 0.0722));
            color = mix(float3(luminance), color, 1.08);
            // 어두운 사진 위에서는 재질 자체를 밝게 들어 올려 고정 회색 라벨의 가독성을 보완한다.
            float lift = mix(0.72, 0.10, smoothstep(0.10, 0.82, luminance));
            color = mix(color, float3(1.0), lift);
            float light = max(dot(normal, normalize(float2(-0.65, -1.0))), 0.0);
            float shade = max(dot(normal, normalize(float2(0.65, 1.0))), 0.0);
            color += pow(light, 5.0) * edge * 0.20;
            color *= 1.0 - shade * edge * 0.035;
            return half4(half3(clamp(color, 0.0, 1.0)), 1.0);
        }
    """.trimIndent())

    fun effect(width: Float, height: Float, blur: Float, rim: Float, bend: Float, dispersion: Float): androidx.compose.ui.graphics.RenderEffect {
        // 폭 확장/회전/큰 글자에서도 렌즈 경계가 실제 캡슐 크기와 일치하도록 매번 갱신한다.
        shader.setFloatUniform("resolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
        shader.setFloatUniform("lensWidth", rim)
        shader.setFloatUniform("bend", bend)
        shader.setFloatUniform("dispersion", dispersion)
        return RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(shader, "contents"),
            RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP),
        ).asComposeRenderEffect()
    }
}
