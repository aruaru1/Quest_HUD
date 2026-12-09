package com.aruaru.questhud.reader

import android.annotation.SuppressLint
import android.graphics.Paint
import android.graphics.PorterDuff
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.xr.compose.platform.LocalSession
import androidx.xr.runtime.Session
import androidx.xr.runtime.math.FloatSize2d
import androidx.xr.runtime.math.IntSize2d
import androidx.xr.runtime.math.Pose
import androidx.xr.runtime.math.Quaternion
import androidx.xr.runtime.math.Vector3
import androidx.xr.scenecore.ExperimentalSurfaceEntityPixelDimensionsApi
import androidx.xr.scenecore.Scene
import androidx.xr.scenecore.SurfaceEntity
import androidx.xr.scenecore.scene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
@OptIn(ExperimentalSurfaceEntityPixelDimensionsApi::class)
fun TransparentSpatialReader(
    state: ReaderState,
    paragraphs: List<String> = sampleParagraphs,
    onAutoAdvance: (Float) -> Unit,
) {
    val session = LocalSession.current ?: return
    var entities by remember { mutableStateOf<List<SurfaceEntity>>(emptyList()) }
    var previousFrame by remember { mutableLongStateOf(0L) }

    DisposableEffect(session, paragraphs) {
        val scene = session.sceneOrNull()
        val created = mutableListOf<SurfaceEntity>()
        if (scene != null) {
            try {
                paragraphs.forEachIndexed { index, paragraph ->
                    val entity = createTransparentSurface(session, scene)
                    created += entity
                    entity.setSurfacePixelDimensions(IntSize2d(1400, 300))
                    drawParagraph(entity, paragraph, index == paragraphs.lastIndex / 2)
                }
            } catch (error: Exception) {
                // Partial creation: take what was already made out of the scene, not half a reader.
                created.detachAll()
                created.clear()
            }
        }
        entities = created.toList()

        onDispose {
            entities = emptyList()
            // SceneCore 1.0.0-beta01 deprecates and restricts Entity.dispose(): entities are
            // reclaimed automatically once detached, so `parent = null` is the public release path.
            created.detachAll()
        }
    }

    LaunchedEffect(state, entities) {
        entities.forEachIndexed { index, entity ->
            val transform = spatialTransform(state, index, entities.size)
            entity.setPose(Pose(transform.position, transform.rotation))
            entity.setScale(transform.scale)
            entity.setAlpha(transform.alpha)
        }
    }

    LaunchedEffect(state.playing) {
        previousFrame = 0L
        while (state.playing) {
            withInfiniteAnimationFrameMillis { frameTime ->
                if (previousFrame != 0L) {
                    val seconds = (frameTime - previousFrame).coerceAtMost(50L) / 1000f
                    onAutoAdvance(seconds * 0.14f)
                }
                previousFrame = frameTime
            }
        }
    }
}

private fun drawParagraph(entity: SurfaceEntity, text: String, emphasized: Boolean) {
    val surface = entity.getSurface()
    val canvas = surface.lockCanvas(null)
    try {
        canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = if (emphasized) 58f else 49f
            typeface = android.graphics.Typeface.create("sans", android.graphics.Typeface.NORMAL)
            setShadowLayer(7f, 0f, 0f, android.graphics.Color.argb(110, 255, 255, 255))
        }
        val textWidth = (canvas.width * 0.9f).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setIncludePad(false)
            .setMaxLines(4)
            .build()
        canvas.save()
        canvas.translate(
            (canvas.width - textWidth) / 2f,
            ((canvas.height - layout.height) / 2f).coerceAtLeast(0f),
        )
        layout.draw(canvas)
        canvas.restore()
    } finally {
        surface.unlockCanvasAndPost(canvas)
    }
}

private fun Session.sceneOrNull(): Scene? = runCatching { scene }.getOrNull()

private fun List<SurfaceEntity>.detachAll() {
    forEach { entity -> runCatching { entity.parent = null } }
}

/**
 * Transparent blending is what lets text float over the passthrough view. In SceneCore
 * 1.0.0-beta01 the create overload that takes a blending mode, and TRANSPARENT itself, are
 * still library-restricted, so the suppression is scoped to this one call.
 */
@SuppressLint("RestrictedApi")
private fun createTransparentSurface(session: Session, scene: Scene): SurfaceEntity = SurfaceEntity.create(
    session = session,
    pose = Pose(Vector3(0f, 0f, -1.5f)),
    shape = SurfaceEntity.Shape.Quad(FloatSize2d(1.55f, 0.3f)),
    stereoMode = SurfaceEntity.StereoMode.MONO,
    mediaBlendingMode = SurfaceEntity.MediaBlendingMode.TRANSPARENT,
    superSampling = SurfaceEntity.SuperSampling.PENTAGON,
    surfaceProtection = SurfaceEntity.SurfaceProtection.NONE,
    parent = scene.activitySpace,
)

private data class SpatialTransform(
    val position: Vector3,
    val rotation: Quaternion = Quaternion.Identity,
    val scale: Float = 1f,
    val alpha: Float = 1f,
)

private fun spatialTransform(state: ReaderState, index: Int, count: Int): SpatialTransform {
    val relative = index - (count - 1) / 2f + state.progress
    return when (state.mode) {
        ReaderMode.VERTICAL -> SpatialTransform(
            position = Vector3(0f, -relative * 0.2f, -1.55f),
            scale = (1f - abs(relative) * 0.06f).coerceAtLeast(0.7f) * state.fontScale,
            alpha = (1f - abs(relative) * 0.19f).coerceIn(0.12f, 1f),
        )
        ReaderMode.HORIZONTAL -> SpatialTransform(
            position = Vector3(relative * 0.95f, 0f, -1.6f),
            scale = (1f - abs(relative) * 0.1f).coerceAtLeast(0.62f) * state.fontScale,
            alpha = (1f - abs(relative) * 0.28f).coerceIn(0.08f, 1f),
        )
        ReaderMode.DEPTH -> SpatialTransform(
            position = Vector3(
                sin(relative * 0.45f) * 0.12f,
                -relative * 0.16f,
                -1.5f + relative * state.depth * 0.16f,
            ),
            scale = (1f / (1f + abs(relative) * 0.14f)).coerceAtLeast(0.62f) * state.fontScale,
            alpha = (1f - abs(relative) * 0.15f).coerceIn(0.1f, 1f),
        )
        ReaderMode.CYLINDER -> {
            val angle = index * (2f * PI.toFloat() / count.coerceAtLeast(1)) + state.progress
            SpatialTransform(
                position = Vector3(
                    sin(angle) * 1.05f,
                    sin(angle * 0.5f) * 0.12f,
                    -1.75f + cos(angle) * 0.42f,
                ),
                rotation = Quaternion.fromEulerAngles(0f, -angle * 0.48f, 0f),
                scale = (0.7f + (cos(angle) + 1f) * 0.12f) * state.fontScale,
                alpha = (0.18f + (cos(angle) + 1f) * 0.4f).coerceIn(0.1f, 1f),
            )
        }
    }
}
