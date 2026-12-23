package com.app.nyx.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.composables.sfsymbols.SfSymbols
import com.composables.sfsymbols.monochrome.SFChevronBackward
import com.composables.sfsymbols.monochrome.SFLock
import com.composables.sfsymbols.monochrome.SFSliderHorizontal3
import com.composables.sfsymbols.monochrome.SFSquareAndArrowUp
import com.composables.sfsymbols.monochrome.SFTrash

/**
 * Authentic Apple SF Symbols icon set (ported from FRAMR v1.0.3 using Jetpack_SF_Symbols 1.1.1)
 * paired with matched rounded SF-style vectors for WhatsApp/NYX-specific glyphs.
 */
object NyxIcons {
    private const val CANVAS = 24.0f

    private inline fun sfCanvas(
        name: String,
        width: Float,
        height: Float,
        targetFill: Float = 0.84f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        autoMirror: Boolean = false,
        content: ImageVector.Builder.() -> Unit,
    ): ImageVector {
        val maxDim = maxOf(width, height).coerceAtLeast(1f)
        val fit = (CANVAS * targetFill) / maxDim
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = CANVAS,
            viewportHeight = CANVAS,
            autoMirror = autoMirror,
        ).apply {
            addGroup(
                translationX = (CANVAS - width * fit) / 2f + offsetX,
                translationY = (CANVAS - height * fit) / 2f + offsetY,
                scaleX = fit,
                scaleY = fit,
            )
            content()
            clearGroup()
        }.build()
    }

    private fun sfIcon(
        regular: ImageVector,
        extraStroke: Float = 0f,
        targetFill: Float = 0.86f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
    ): ImageVector {
        val pad = extraStroke / 2f
        return sfCanvas(
            name = regular.name + ".norm",
            width = regular.viewportWidth + pad * 2f,
            height = regular.viewportHeight + pad * 2f,
            targetFill = targetFill,
            offsetX = offsetX,
            offsetY = offsetY,
            autoMirror = regular.autoMirror,
        ) {
            addGroup(translationX = pad, translationY = pad)
            copyInto(this, regular.root, extraStroke)
            clearGroup()
        }
    }

    private fun copyInto(builder: ImageVector.Builder, group: VectorGroup, extraStroke: Float) {
        for (node in group) {
            when (node) {
                is VectorGroup -> {
                    builder.addGroup(
                        name = node.name,
                        rotate = node.rotation,
                        pivotX = node.pivotX,
                        pivotY = node.pivotY,
                        scaleX = node.scaleX,
                        scaleY = node.scaleY,
                        translationX = node.translationX,
                        translationY = node.translationY,
                        clipPathData = node.clipPathData,
                    )
                    copyInto(builder, node, extraStroke)
                    builder.clearGroup()
                }
                is VectorPath -> builder.addPath(
                    pathData = node.pathData,
                    pathFillType = node.pathFillType,
                    name = node.name,
                    fill = node.fill,
                    fillAlpha = 1f,
                    stroke = if (extraStroke > 0f) (node.stroke ?: node.fill) else node.stroke,
                    strokeAlpha = 1f,
                    strokeLineWidth = if (extraStroke > 0f) node.strokeLineWidth + extraStroke else node.strokeLineWidth,
                    strokeLineCap = node.strokeLineCap,
                    strokeLineJoin = StrokeJoin.Round,
                    strokeLineMiter = node.strokeLineMiter,
                )
            }
        }
    }

    private fun strokeIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    /** Genuine Apple SF Symbols from Jetpack_SF_Symbols 1.1.1 (same as FRAMR v1.0.3) */
    val DeletedRadar: ImageVector by lazy { sfIcon(SfSymbols.Monochrome.SFTrash, targetFill = 0.88f) }
    val Settings: ImageVector by lazy { sfIcon(SfSymbols.Monochrome.SFSliderHorizontal3, targetFill = 0.88f) }
    val Back: ImageVector by lazy { sfIcon(SfSymbols.Monochrome.SFChevronBackward, extraStroke = 0.08f, targetFill = 0.78f, offsetX = -0.5f) }
    val Lock: ImageVector by lazy { sfIcon(SfSymbols.Monochrome.SFLock, targetFill = 0.82f) }
    val Share: ImageVector by lazy { sfIcon(SfSymbols.Monochrome.SFSquareAndArrowUp, targetFill = 0.88f, offsetY = -0.3f) }

    /** Minimalist Night Phantom ghost silhouette (NYX brand mark). */
    val Phantom: ImageVector by lazy {
        ImageVector.Builder(
            name = "Phantom",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd
            ) {
                moveTo(12f, 2.6f)
                curveTo(7.4f, 2.6f, 4.2f, 5.9f, 4.2f, 10.6f)
                lineTo(4.2f, 19.8f)
                curveTo(4.2f, 20.8f, 5.3f, 21.4f, 6.1f, 20.8f)
                lineTo(8.3f, 19.2f)
                curveTo(8.9f, 18.8f, 9.7f, 18.8f, 10.3f, 19.2f)
                lineTo(11.4f, 20.0f)
                curveTo(11.8f, 20.3f, 12.2f, 20.3f, 12.6f, 20.0f)
                lineTo(13.7f, 19.2f)
                curveTo(14.3f, 18.8f, 15.1f, 18.8f, 15.7f, 19.2f)
                lineTo(17.9f, 20.8f)
                curveTo(18.7f, 21.4f, 19.8f, 20.8f, 19.8f, 19.8f)
                lineTo(19.8f, 10.6f)
                curveTo(19.8f, 5.9f, 16.6f, 2.6f, 12f, 2.6f)
                close()
                moveTo(9.3f, 9.6f)
                arcTo(1.25f, 1.55f, 0f, true, false, 9.3f, 12.7f)
                arcTo(1.25f, 1.55f, 0f, true, false, 9.3f, 9.6f)
                close()
                moveTo(14.7f, 9.6f)
                arcTo(1.25f, 1.55f, 0f, true, false, 14.7f, 12.7f)
                arcTo(1.25f, 1.55f, 0f, true, false, 14.7f, 9.6f)
                close()
            }
        }.build()
    }

    val Chats: ImageVector by lazy {
        strokeIcon("Chats") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20.5f, 11.4f)
                curveTo(20.5f, 15.7f, 16.7f, 19.2f, 12f, 19.2f)
                curveTo(10.5f, 19.2f, 9.1f, 18.8f, 7.9f, 18.2f)
                lineTo(3.9f, 19.5f)
                lineTo(5.1f, 15.8f)
                curveTo(4.1f, 14.5f, 3.5f, 13.0f, 3.5f, 11.4f)
                curveTo(3.5f, 7.1f, 7.3f, 3.6f, 12f, 3.6f)
                curveTo(16.7f, 3.6f, 20.5f, 7.1f, 20.5f, 11.4f)
                close()
            }
        }
    }

    val ViewOnceEye: ImageVector by lazy {
        strokeIcon("ViewOnceEye") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(2.5f, 12f)
                curveTo(4.8f, 7.6f, 8.2f, 5.5f, 12f, 5.5f)
                curveTo(15.8f, 5.5f, 19.2f, 7.6f, 21.5f, 12f)
                curveTo(19.2f, 16.4f, 15.8f, 18.5f, 12f, 18.5f)
                curveTo(8.2f, 18.5f, 4.8f, 16.4f, 2.5f, 12f)
                close()
                moveTo(12f, 9f)
                arcTo(3f, 3f, 0f, true, false, 12f, 15f)
                arcTo(3f, 3f, 0f, true, false, 12f, 9f)
                close()
            }
        }
    }

    val VaultBell: ImageVector by lazy {
        strokeIcon("VaultBell") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(18f, 15.5f)
                lineTo(18f, 10.5f)
                curveTo(18f, 7.1f, 15.3f, 4.4f, 12f, 4.4f)
                curveTo(8.7f, 4.4f, 6f, 7.1f, 6f, 10.5f)
                lineTo(6f, 15.5f)
                lineTo(4.2f, 17.5f)
                lineTo(19.8f, 17.5f)
                close()
                moveTo(9.8f, 20.2f)
                curveTo(10.4f, 21.0f, 11.2f, 21.4f, 12f, 21.4f)
                curveTo(12.8f, 21.4f, 13.6f, 21.0f, 14.2f, 20.2f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11f, 4.2f)
                arcTo(6.8f, 6.8f, 0f, true, false, 11f, 17.8f)
                arcTo(6.8f, 6.8f, 0f, true, false, 11f, 4.2f)
                close()
                moveTo(16.2f, 16.2f)
                lineTo(20.4f, 20.4f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(6.2f, 6.2f)
                lineTo(17.8f, 17.8f)
                moveTo(17.8f, 6.2f)
                lineTo(6.2f, 17.8f)
            }
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4.2f)
                lineTo(12f, 15.2f)
                moveTo(7.8f, 11.2f)
                lineTo(12f, 15.6f)
                lineTo(16.2f, 11.2f)
                moveTo(4.8f, 19.2f)
                lineTo(19.2f, 19.2f)
            }
        }
    }

    val Copy: ImageVector by lazy {
        strokeIcon("Copy") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 9f)
                lineTo(18.5f, 9f)
                curveTo(19.6f, 9f, 20.5f, 9.9f, 20.5f, 11f)
                lineTo(20.5f, 19f)
                curveTo(20.5f, 20.1f, 19.6f, 21f, 18.5f, 21f)
                lineTo(10.5f, 21f)
                curveTo(9.4f, 21f, 8.5f, 20.1f, 8.5f, 19f)
                lineTo(8.5f, 11f)
                curveTo(8.5f, 9.9f, 9.4f, 9f, 10.5f, 9f)
                moveTo(15.5f, 9f)
                lineTo(15.5f, 5.5f)
                curveTo(15.5f, 4.4f, 14.6f, 3.5f, 13.5f, 3.5f)
                lineTo(5.5f, 3.5f)
                curveTo(4.4f, 3.5f, 3.5f, 4.4f, 3.5f, 5.5f)
                lineTo(3.5f, 13.5f)
                curveTo(3.5f, 14.6f, 4.4f, 15.5f, 5.5f, 15.5f)
                lineTo(8.5f, 15.5f)
            }
        }
    }

    val LinkPair: ImageVector by lazy {
        strokeIcon("LinkPair") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10.2f, 13.8f)
                curveTo(11.4f, 15.0f, 13.3f, 15.0f, 14.5f, 13.8f)
                lineTo(18.2f, 10.1f)
                curveTo(19.4f, 8.9f, 19.4f, 7.0f, 18.2f, 5.8f)
                curveTo(17.0f, 4.6f, 15.1f, 4.6f, 13.9f, 5.8f)
                lineTo(12.2f, 7.5f)
                moveTo(13.8f, 10.2f)
                curveTo(12.6f, 9.0f, 10.7f, 9.0f, 9.5f, 10.2f)
                lineTo(5.8f, 13.9f)
                curveTo(4.6f, 15.1f, 4.6f, 17.0f, 5.8f, 18.2f)
                curveTo(7.0f, 19.4f, 8.9f, 19.4f, 10.1f, 18.2f)
                lineTo(11.8f, 16.5f)
            }
        }
    }

    val ShieldCheck: ImageVector by lazy {
        strokeIcon("ShieldCheck") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.2f)
                lineTo(19.2f, 6.0f)
                lineTo(19.2f, 11.6f)
                curveTo(19.2f, 16.2f, 16.0f, 19.6f, 12f, 21.0f)
                curveTo(8.0f, 19.6f, 4.8f, 16.2f, 4.8f, 11.6f)
                lineTo(4.8f, 6.0f)
                close()
                moveTo(9.0f, 12.2f)
                lineTo(11.2f, 14.4f)
                lineTo(15.4f, 9.8f)
            }
        }
    }

    val Play: ImageVector by lazy {
        ImageVector.Builder(
            name = "Play",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(8.0f, 5.6f)
                lineTo(18.8f, 12.0f)
                lineTo(8.0f, 18.4f)
                close()
            }
        }.build()
    }

    val AudioWave: ImageVector by lazy {
        strokeIcon("AudioWave") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4.5f, 10f); lineTo(4.5f, 14f)
                moveTo(8.2f, 6.5f); lineTo(8.2f, 17.5f)
                moveTo(12f, 4.5f); lineTo(12f, 19.5f)
                moveTo(15.8f, 7.5f); lineTo(15.8f, 16.5f)
                moveTo(19.5f, 10f); lineTo(19.5f, 14f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19.2f, 11.8f)
                arcTo(7.2f, 7.2f, 0f, true, true, 16.8f, 6.4f)
                lineTo(19.5f, 8.6f)
                moveTo(19.5f, 4.2f)
                lineTo(19.5f, 8.6f)
                lineTo(15.1f, 8.6f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.2f, 5.5f)
                lineTo(15.7f, 12.0f)
                lineTo(9.2f, 18.5f)
            }
        }
    }

    val KeyOtp: ImageVector by lazy {
        strokeIcon("KeyOtp") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8.2f, 8.5f)
                arcTo(4.2f, 4.2f, 0f, true, false, 8.2f, 16.9f)
                arcTo(4.2f, 4.2f, 0f, true, false, 8.2f, 8.5f)
                close()
                moveTo(12.2f, 12.7f)
                lineTo(20.5f, 12.7f)
                moveTo(17.2f, 12.7f)
                lineTo(17.2f, 16.0f)
                moveTo(20.0f, 12.7f)
                lineTo(20.0f, 15.2f)
            }
        }
    }

    val Backspace: ImageVector by lazy {
        strokeIcon("Backspace") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.2f, 5.5f)
                lineTo(20.2f, 5.5f)
                curveTo(21.0f, 5.5f, 21.5f, 6.0f, 21.5f, 6.8f)
                lineTo(21.5f, 17.2f)
                curveTo(21.5f, 18.0f, 21.0f, 18.5f, 20.2f, 18.5f)
                lineTo(9.2f, 18.5f)
                lineTo(3.2f, 12.0f)
                close()
                moveTo(12.4f, 9.6f)
                lineTo(17.2f, 14.4f)
                moveTo(17.2f, 9.6f)
                lineTo(12.4f, 14.4f)
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        strokeIcon("ArrowUp") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 18.5f)
                lineTo(12f, 5.8f)
                moveTo(6.8f, 11.0f)
                lineTo(12f, 5.6f)
                lineTo(17.2f, 11.0f)
            }
        }
    }

    val EclipseEye: ImageVector by lazy {
        ImageVector.Builder(
            name = "NyxEclipseEye",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                pathFillType = PathFillType.EvenOdd
            ) {
                // Almond eye outer silhouette
                moveTo(2f, 12f)
                curveTo(4.6f, 7.6f, 8.1f, 5.6f, 12f, 5.6f)
                curveTo(15.9f, 5.6f, 19.4f, 7.6f, 22f, 12f)
                curveTo(19.4f, 16.4f, 15.9f, 18.4f, 12f, 18.4f)
                curveTo(8.1f, 18.4f, 4.6f, 16.4f, 2f, 12f)
                close()
                // Inner circular iris cutout
                moveTo(12f, 8.3f)
                curveTo(9.96f, 8.3f, 8.3f, 9.96f, 8.3f, 12f)
                curveTo(8.3f, 14.04f, 9.96f, 15.7f, 12f, 15.7f)
                curveTo(14.04f, 15.7f, 15.7f, 14.04f, 15.7f, 12f)
                curveTo(15.7f, 9.96f, 14.04f, 8.3f, 12f, 8.3f)
                close()
            }
            // Crescent pupil mark inside
            path(fill = SolidColor(Color.Black)) {
                moveTo(11.3f, 9.6f)
                curveTo(10.0f, 10.1f, 9.4f, 11.5f, 9.9f, 12.8f)
                curveTo(10.4f, 14.1f, 11.8f, 14.7f, 13.1f, 14.2f)
                curveTo(13.6f, 14.0f, 14.0f, 13.6f, 14.3f, 13.1f)
                curveTo(13.2f, 13.3f, 12.1f, 12.7f, 11.7f, 11.7f)
                curveTo(11.3f, 10.9f, 11.5f, 10.1f, 12.0f, 9.5f)
                curveTo(11.8f, 9.5f, 11.5f, 9.5f, 11.3f, 9.6f)
                close()
            }
        }.build()
    }

    val Pin: ImageVector by lazy {
        strokeIcon("NyxPin") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.5f, 4.5f)
                lineTo(19.5f, 8.5f)
                lineTo(16.5f, 11.5f)
                lineTo(16.5f, 14.5f)
                lineTo(14.5f, 16.5f)
                lineTo(7.5f, 9.5f)
                lineTo(9.5f, 7.5f)
                lineTo(12.5f, 7.5f)
                close()
                moveTo(11f, 13f)
                lineTo(5f, 19f)
            }
        }
    }

    val Archive: ImageVector by lazy {
        strokeIcon("NyxArchive") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 5.5f)
                lineTo(20f, 5.5f)
                lineTo(20f, 9f)
                lineTo(4f, 9f)
                close()
                moveTo(5.5f, 9f)
                lineTo(5.5f, 18.5f)
                curveTo(5.5f, 19.3f, 6.2f, 20f, 7f, 20f)
                lineTo(17f, 20f)
                curveTo(17.8f, 20f, 18.5f, 19.3f, 18.5f, 18.5f)
                lineTo(18.5f, 9f)
                moveTo(10f, 13f)
                lineTo(14f, 13f)
            }
        }
    }

    val Wallpaper: ImageVector by lazy {
        strokeIcon("NyxWallpaper") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 4.5f)
                lineTo(19f, 4.5f)
                curveTo(20.1f, 4.5f, 21f, 5.4f, 21f, 6.5f)
                lineTo(21f, 17.5f)
                curveTo(21f, 18.6f, 20.1f, 19.5f, 19f, 19.5f)
                lineTo(5f, 19.5f)
                curveTo(3.9f, 19.5f, 3f, 18.6f, 3f, 17.5f)
                lineTo(3f, 6.5f)
                curveTo(3f, 5.4f, 3.9f, 4.5f, 5f, 4.5f)
                close()
                moveTo(4.5f, 16.5f)
                lineTo(9.5f, 11.5f)
                lineTo(13.5f, 15.5f)
                lineTo(16f, 13f)
                lineTo(19.5f, 16.5f)
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.5f, 8.2f)
                curveTo(14.7f, 8.2f, 14f, 8.9f, 14f, 9.7f)
                curveTo(14f, 10.5f, 14.7f, 11.2f, 15.5f, 11.2f)
                curveTo(16.3f, 11.2f, 17f, 10.5f, 17f, 9.7f)
                curveTo(17f, 8.9f, 16.3f, 8.2f, 15.5f, 8.2f)
                close()
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("NyxCheck") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12.5f)
                lineTo(9.8f, 17.2f)
                lineTo(19f, 7.5f)
            }
        }
    }

    val Sun: ImageVector by lazy {
        ImageVector.Builder(
            name = "Sun",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 7.5f)
                arcToRelative(4.5f, 4.5f, 0f, true, true, 0f, 9f)
                arcToRelative(4.5f, 4.5f, 0f, true, true, 0f, -9f)
                moveTo(12f, 2.5f); lineTo(12f, 4.5f)
                moveTo(12f, 19.5f); lineTo(12f, 21.5f)
                moveTo(4.5f, 12f); lineTo(2.5f, 12f)
                moveTo(21.5f, 12f); lineTo(19.5f, 12f)
                moveTo(6.3f, 6.3f); lineTo(4.9f, 4.9f)
                moveTo(19.1f, 19.1f); lineTo(17.7f, 17.7f)
                moveTo(17.7f, 6.3f); lineTo(19.1f, 4.9f)
                moveTo(4.9f, 19.1f); lineTo(6.3f, 17.7f)
            }
        }.build()
    }

    val Moon: ImageVector by lazy {
        ImageVector.Builder(
            name = "Moon",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20.5f, 14.5f)
                arcToRelative(8.5f, 8.5f, 0f, true, true, -11f, -11f)
                arcToRelative(7f, 7f, 0f, false, false, 11f, 11f)
                close()
            }
        }.build()
    }
}
