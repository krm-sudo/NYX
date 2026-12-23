package com.app.nyx.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 100% pure Compose vector icons (SF Symbols 27 style + Night Phantom emblem).
 * Zero dependency on material-icons-extended for fast builds and clean iOS 26/27 aesthetics.
 */
object NyxIcons {
    private fun strokeIcon(
        name: String,
        strokeWidth: Float = 1.9f,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    /** Minimalist Night Phantom ghost silhouette (brand mark). */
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
                // Left eye cutout
                moveTo(9.3f, 9.6f)
                arcTo(1.25f, 1.55f, 0f, true, false, 9.3f, 12.7f)
                arcTo(1.25f, 1.55f, 0f, true, false, 9.3f, 9.6f)
                close()
                // Right eye cutout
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
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20.5f, 11.5f)
                curveTo(20.5f, 15.9f, 16.7f, 19.5f, 12f, 19.5f)
                curveTo(10.5f, 19.5f, 9.1f, 19.1f, 7.9f, 18.5f)
                lineTo(3.8f, 19.8f)
                lineTo(5.0f, 16.0f)
                curveTo(4.0f, 14.7f, 3.5f, 13.2f, 3.5f, 11.5f)
                curveTo(3.5f, 7.1f, 7.3f, 3.5f, 12f, 3.5f)
                curveTo(16.7f, 3.5f, 20.5f, 7.1f, 20.5f, 11.5f)
                close()
            }
        }
    }

    val DeletedRadar: ImageVector by lazy {
        strokeIcon("DeletedRadar") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 6.5f)
                lineTo(20f, 6.5f)
                moveTo(9.5f, 6.5f)
                lineTo(10.2f, 4.2f)
                lineTo(13.8f, 4.2f)
                lineTo(14.5f, 6.5f)
                moveTo(6.2f, 6.5f)
                lineTo(7.2f, 19.2f)
                curveTo(7.3f, 20.2f, 8.1f, 21f, 9.1f, 21f)
                lineTo(14.9f, 21f)
                curveTo(15.9f, 21f, 16.7f, 20.2f, 16.8f, 19.2f)
                lineTo(17.8f, 6.5f)
                moveTo(10f, 11f)
                lineTo(10f, 16.8f)
                moveTo(14f, 11f)
                lineTo(14f, 16.8f)
            }
        }
    }

    val ViewOnceEye: ImageVector by lazy {
        strokeIcon("ViewOnceEye") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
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
                strokeLineWidth = 1.9f,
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
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(11f, 4.2f)
                arcTo(6.8f, 6.8f, 0f, true, false, 11f, 17.8f)
                arcTo(6.8f, 6.8f, 0f, true, false, 11f, 4.2f)
                close()
                moveTo(16.2f, 16.2f)
                lineTo(20.5f, 20.5f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        strokeIcon("Settings") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                // Classic rounded gearshape outline (unmistakably Settings, not sun/theme)
                moveTo(12f, 8.7f)
                arcTo(3.3f, 3.3f, 0f, true, false, 12f, 15.3f)
                arcTo(3.3f, 3.3f, 0f, true, false, 12f, 8.7f)
                close()
                moveTo(19.4f, 15f)
                arcTo(1.65f, 1.65f, 0f, false, false, 19.73f, 16.82f)
                lineTo(19.79f, 16.88f)
                arcTo(2f, 2f, 0f, true, true, 16.96f, 19.71f)
                lineTo(16.9f, 19.65f)
                arcTo(1.65f, 1.65f, 0f, false, false, 15.08f, 19.32f)
                arcTo(1.65f, 1.65f, 0f, false, false, 14.08f, 20.83f)
                lineTo(14.08f, 21f)
                arcTo(2f, 2f, 0f, true, true, 10.08f, 21f)
                lineTo(10.08f, 20.91f)
                arcTo(1.65f, 1.65f, 0f, false, false, 9.0f, 19.4f)
                arcTo(1.65f, 1.65f, 0f, false, false, 7.18f, 19.73f)
                lineTo(7.12f, 19.79f)
                arcTo(2f, 2f, 0f, true, true, 4.29f, 16.96f)
                lineTo(4.35f, 16.9f)
                arcTo(1.65f, 1.65f, 0f, false, false, 4.68f, 15.08f)
                arcTo(1.65f, 1.65f, 0f, false, false, 3.17f, 14.08f)
                lineTo(3f, 14.08f)
                arcTo(2f, 2f, 0f, true, true, 3f, 10.08f)
                lineTo(3.09f, 10.08f)
                arcTo(1.65f, 1.65f, 0f, false, false, 4.6f, 9.0f)
                arcTo(1.65f, 1.65f, 0f, false, false, 4.27f, 7.18f)
                lineTo(4.21f, 7.12f)
                arcTo(2f, 2f, 0f, true, true, 7.04f, 4.29f)
                lineTo(7.1f, 4.35f)
                arcTo(1.65f, 1.65f, 0f, false, false, 8.92f, 4.68f)
                lineTo(9.0f, 4.68f)
                arcTo(1.65f, 1.65f, 0f, false, false, 10.0f, 3.17f)
                lineTo(10.0f, 3f)
                arcTo(2f, 2f, 0f, true, true, 14.0f, 3f)
                lineTo(14.0f, 3.09f)
                arcTo(1.65f, 1.65f, 0f, false, false, 15.0f, 4.6f)
                arcTo(1.65f, 1.65f, 0f, false, false, 16.82f, 4.27f)
                lineTo(16.88f, 4.21f)
                arcTo(2f, 2f, 0f, true, true, 19.71f, 7.04f)
                lineTo(19.65f, 7.1f)
                arcTo(1.65f, 1.65f, 0f, false, false, 19.32f, 8.92f)
                lineTo(19.32f, 9.0f)
                arcTo(1.65f, 1.65f, 0f, false, false, 20.83f, 10.0f)
                lineTo(21f, 10.0f)
                arcTo(2f, 2f, 0f, true, true, 21f, 14.0f)
                lineTo(20.91f, 14.0f)
                arcTo(1.65f, 1.65f, 0f, false, false, 19.4f, 15.0f)
                close()
            }
        }
    }

    val Back: ImageVector by lazy {
        strokeIcon("Back") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.2f, 4.8f)
                lineTo(8.0f, 12.0f)
                lineTo(15.2f, 19.2f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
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
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4.2f)
                lineTo(12f, 15.2f)
                moveTo(7.8f, 11.2f)
                lineTo(12f, 15.5f)
                lineTo(16.2f, 11.2f)
                moveTo(4.5f, 19.5f)
                lineTo(19.5f, 19.5f)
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
                lineTo(19f, 9f)
                lineTo(19f, 19f)
                lineTo(9f, 19f)
                close()
                moveTo(15f, 9f)
                lineTo(15f, 5f)
                lineTo(5f, 5f)
                lineTo(5f, 15f)
                lineTo(9f, 15f)
            }
        }
    }

    val LinkPair: ImageVector by lazy {
        strokeIcon("LinkPair") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10.2f, 13.8f)
                lineTo(13.8f, 10.2f)
                moveTo(8.5f, 16.8f)
                lineTo(6.8f, 18.5f)
                curveTo(5.3f, 20.0f, 2.9f, 20.0f, 1.5f, 18.5f)
                curveTo(0.1f, 17.1f, 0.1f, 14.7f, 1.5f, 13.2f)
                lineTo(5.0f, 9.7f)
                curveTo(6.4f, 8.3f, 8.8f, 8.3f, 10.2f, 9.7f)
                moveTo(15.5f, 7.2f)
                lineTo(17.2f, 5.5f)
                curveTo(18.7f, 4.0f, 21.1f, 4.0f, 22.5f, 5.5f)
                curveTo(23.9f, 6.9f, 23.9f, 9.3f, 22.5f, 10.8f)
                lineTo(19.0f, 14.3f)
                curveTo(17.6f, 15.7f, 15.2f, 15.7f, 13.8f, 14.3f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("Lock") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 10.5f)
                lineTo(18f, 10.5f)
                lineTo(18f, 20f)
                lineTo(6f, 20f)
                close()
                moveTo(8.5f, 10.5f)
                lineTo(8.5f, 7.5f)
                curveTo(8.5f, 5.5f, 10.1f, 4f, 12f, 4f)
                curveTo(13.9f, 4f, 15.5f, 5.5f, 15.5f, 7.5f)
                lineTo(15.5f, 10.5f)
            }
        }
    }

    val ShieldCheck: ImageVector by lazy {
        strokeIcon("ShieldCheck") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.2f)
                lineTo(19.2f, 6.0f)
                lineTo(19.2f, 11.6f)
                curveTo(19.2f, 16.2f, 16.1f, 19.6f, 12f, 21.0f)
                curveTo(7.9f, 19.6f, 4.8f, 16.2f, 4.8f, 11.6f)
                lineTo(4.8f, 6.0f)
                close()
                moveTo(9.0f, 12.2f)
                lineTo(11.1f, 14.3f)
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
                moveTo(8f, 5.5f)
                lineTo(19f, 12f)
                lineTo(8f, 18.5f)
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
                moveTo(4.5f, 10f)
                lineTo(4.5f, 14f)
                moveTo(8.2f, 7f)
                lineTo(8.2f, 17f)
                moveTo(12f, 4.5f)
                lineTo(12f, 19.5f)
                moveTo(15.8f, 7.5f)
                lineTo(15.8f, 16.5f)
                moveTo(19.5f, 10f)
                lineTo(19.5f, 14f)
            }
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19.5f, 12f)
                arcTo(7.5f, 7.5f, 0f, true, true, 17.3f, 6.7f)
                moveTo(19.5f, 4.2f)
                lineTo(19.5f, 8.2f)
                lineTo(15.5f, 8.2f)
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
                lineTo(15.6f, 12.0f)
                lineTo(9.2f, 18.5f)
            }
        }
    }

    val KeyOtp: ImageVector by lazy {
        strokeIcon("KeyOtp") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8.2f, 8.5f)
                arcTo(3.8f, 3.8f, 0f, true, false, 8.2f, 16.1f)
                arcTo(3.8f, 3.8f, 0f, true, false, 8.2f, 8.5f)
                close()
                moveTo(12f, 12.3f)
                lineTo(20.2f, 12.3f)
                moveTo(17.5f, 12.3f)
                lineTo(17.5f, 15.2f)
                moveTo(20.2f, 12.3f)
                lineTo(20.2f, 14.6f)
            }
        }
    }

    val Backspace: ImageVector by lazy {
        strokeIcon("Backspace") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.2f, 6.5f)
                lineTo(20f, 6.5f)
                lineTo(20f, 17.5f)
                lineTo(9.2f, 17.5f)
                lineTo(4.2f, 12f)
                close()
                moveTo(12.2f, 9.8f)
                lineTo(16.6f, 14.2f)
                moveTo(16.6f, 9.8f)
                lineTo(12.2f, 14.2f)
            }
        }
    }

    val ArrowUp: ImageVector by lazy {
        strokeIcon("ArrowUp") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.3f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 19.2f)
                lineTo(12f, 5.2f)
                moveTo(6.5f, 10.5f)
                lineTo(12f, 5.0f)
                lineTo(17.5f, 10.5f)
            }
        }
    }
}
