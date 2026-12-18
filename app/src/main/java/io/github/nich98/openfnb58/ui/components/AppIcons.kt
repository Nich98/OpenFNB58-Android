package io.github.nich98.openfnb58.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Lightweight set of only the Material Rounded icons used in OpenFNB58,
 * avoiding the ~44 MB material-icons-extended DEX overhead.
 */
object AppIcons {

    val PlayArrow: ImageVector by lazy {
        icon("PlayArrow") {
            moveTo(8f, 6.82f)
            verticalLineToRelative(10.36f)
            curveToRelative(0f, 0.79f, 0.87f, 1.27f, 1.54f, 0.84f)
            lineToRelative(8.14f, -5.18f)
            curveToRelative(0.62f, -0.39f, 0.62f, -1.29f, 0f, -1.69f)
            lineTo(9.54f, 5.98f)
            curveTo(8.87f, 5.55f, 8f, 6.03f, 8f, 6.82f)
            close()
        }
    }

    val Stop: ImageVector by lazy {
        icon("Stop") {
            moveTo(8f, 6f)
            horizontalLineToRelative(8f)
            curveToRelative(1.1f, 0f, 2f, 0.9f, 2f, 2f)
            verticalLineToRelative(8f)
            curveToRelative(0f, 1.1f, -0.9f, 2f, -2f, 2f)
            horizontalLineTo(8f)
            curveToRelative(-1.1f, 0f, -2f, -0.9f, -2f, -2f)
            verticalLineTo(8f)
            curveToRelative(0f, -1.1f, 0.9f, -2f, 2f, -2f)
            close()
        }
    }

    val Close: ImageVector by lazy {
        icon("Close") {
            moveTo(18.3f, 5.71f)
            curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
            lineTo(12f, 10.59f)
            lineTo(7.11f, 5.7f)
            curveToRelative(-0.39f, -0.39f, -1.02f, -0.39f, -1.41f, 0f)
            curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
            lineTo(10.59f, 12f)
            lineTo(5.7f, 16.89f)
            curveToRelative(-0.39f, 0.39f, -0.39f, 1.02f, 0f, 1.41f)
            curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
            lineTo(12f, 13.41f)
            lineToRelative(4.89f, 4.89f)
            curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
            curveToRelative(0.39f, -0.39f, 0.39f, -1.02f, 0f, -1.41f)
            lineTo(13.41f, 12f)
            lineToRelative(4.89f, -4.89f)
            curveToRelative(0.38f, -0.38f, 0.38f, -1.02f, 0f, -1.4f)
            close()
        }
    }

    val Bolt: ImageVector by lazy {
        icon("Bolt") {
            moveTo(10.67f, 21f)
            curveToRelative(-0.35f, 0f, -0.62f, -0.31f, -0.57f, -0.66f)
            lineTo(11f, 14f)
            horizontalLineTo(7.5f)
            curveToRelative(-0.88f, 0f, -0.33f, -0.75f, -0.31f, -0.78f)
            curveToRelative(1.26f, -2.23f, 3.15f, -5.53f, 5.65f, -9.93f)
            curveToRelative(0.1f, -0.18f, 0.3f, -0.29f, 0.5f, -0.29f)
            curveToRelative(0.35f, 0f, 0.62f, 0.31f, 0.57f, 0.66f)
            lineTo(13.01f, 10f)
            horizontalLineToRelative(3.51f)
            curveToRelative(0.4f, 0f, 0.62f, 0.19f, 0.4f, 0.66f)
            curveToRelative(-3.29f, 5.74f, -5.2f, 9.09f, -5.75f, 10.05f)
            curveToRelative(-0.1f, 0.18f, -0.29f, 0.29f, -0.5f, 0.29f)
            close()
        }
    }

    val Flag: ImageVector by lazy {
        icon("Flag") {
            moveTo(14.4f, 6f)
            lineToRelative(-0.24f, -1.2f)
            curveToRelative(-0.09f, -0.46f, -0.5f, -0.8f, -0.98f, -0.8f)
            horizontalLineTo(6f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            verticalLineToRelative(15f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            reflectiveCurveToRelative(1f, -0.45f, 1f, -1f)
            verticalLineToRelative(-6f)
            horizontalLineToRelative(5.6f)
            lineToRelative(0.24f, 1.2f)
            curveToRelative(0.09f, 0.47f, 0.5f, 0.8f, 0.98f, 0.8f)
            horizontalLineTo(19f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            verticalLineTo(7f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            horizontalLineToRelative(-4.6f)
            close()
        }
    }

    val Download: ImageVector by lazy {
        icon("Download") {
            moveTo(16.59f, 9f)
            horizontalLineTo(15f)
            verticalLineTo(4f)
            curveToRelative(0f, -0.55f, -0.45f, -1f, -1f, -1f)
            horizontalLineToRelative(-4f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            verticalLineToRelative(5f)
            horizontalLineTo(7.41f)
            curveToRelative(-0.89f, 0f, -1.34f, 1.08f, -0.71f, 1.71f)
            lineToRelative(4.59f, 4.59f)
            curveToRelative(0.39f, 0.39f, 1.02f, 0.39f, 1.41f, 0f)
            lineToRelative(4.59f, -4.59f)
            curveToRelative(0.63f, -0.63f, 0.19f, -1.71f, -0.7f, -1.71f)
            close()
            moveTo(5f, 19f)
            curveToRelative(0f, 0.55f, 0.45f, 1f, 1f, 1f)
            horizontalLineToRelative(12f)
            curveToRelative(0.55f, 0f, 1f, -0.45f, 1f, -1f)
            reflectiveCurveToRelative(-0.45f, -1f, -1f, -1f)
            horizontalLineTo(6f)
            curveToRelative(-0.55f, 0f, -1f, 0.45f, -1f, 1f)
            close()
        }
    }

    val Schedule: ImageVector by lazy {
        icon("Schedule") {
            moveTo(11.99f, 2f)
            curveTo(6.47f, 2f, 2f, 6.48f, 2f, 12f)
            reflectiveCurveToRelative(4.47f, 10f, 9.99f, 10f)
            curveTo(17.52f, 22f, 22f, 17.52f, 22f, 12f)
            reflectiveCurveTo(17.52f, 2f, 11.99f, 2f)
            close()
            moveTo(12f, 20f)
            curveToRelative(-4.42f, 0f, -8f, -3.58f, -8f, -8f)
            reflectiveCurveToRelative(3.58f, -8f, 8f, -8f)
            reflectiveCurveToRelative(8f, 3.58f, 8f, 8f)
            reflectiveCurveToRelative(-3.58f, 8f, -8f, 8f)
            close()
            moveTo(12.5f, 7f)
            horizontalLineTo(11f)
            verticalLineToRelative(6f)
            lineToRelative(5.25f, 3.15f)
            lineToRelative(0.75f, -1.23f)
            lineToRelative(-4.5f, -2.67f)
            close()
        }
    }

    val Bluetooth: ImageVector by lazy {
        icon("Bluetooth") {
            moveTo(17.71f, 7.71f)
            lineTo(12f, 2f)
            horizontalLineToRelative(-1f)
            verticalLineToRelative(7.59f)
            lineTo(6.41f, 5f)
            lineTo(5f, 6.41f)
            lineTo(10.59f, 12f)
            lineTo(5f, 17.59f)
            lineTo(6.41f, 19f)
            lineTo(11f, 14.41f)
            verticalLineTo(22f)
            horizontalLineToRelative(1f)
            lineToRelative(5.71f, -5.71f)
            lineToRelative(-4.3f, -4.29f)
            lineToRelative(4.3f, -4.29f)
            close()
            moveTo(13f, 5.83f)
            lineToRelative(1.88f, 1.88f)
            lineTo(13f, 9.59f)
            verticalLineTo(5.83f)
            close()
            moveTo(14.88f, 16.29f)
            lineTo(13f, 18.17f)
            verticalLineToRelative(-3.76f)
            lineToRelative(1.88f, 1.88f)
            close()
        }
    }

    val BluetoothSearching: ImageVector by lazy {
        icon("BluetoothSearching") {
            moveTo(14.24f, 12.01f)
            lineToRelative(2.32f, 2.32f)
            curveToRelative(0.28f, -0.72f, 0.44f, -1.51f, 0.44f, -2.33f)
            reflectiveCurveToRelative(-0.16f, -1.59f, -0.43f, -2.31f)
            lineToRelative(-2.33f, 2.32f)
            close()
            moveTo(19.53f, 6.71f)
            lineToRelative(-1.26f, 1.26f)
            curveToRelative(0.63f, 1.21f, 0.98f, 2.57f, 0.98f, 4.02f)
            reflectiveCurveToRelative(-0.36f, 2.82f, -0.98f, 4.02f)
            lineToRelative(1.2f, 1.2f)
            curveToRelative(0.97f, -1.54f, 1.54f, -3.36f, 1.54f, -5.31f)
            reflectiveCurveToRelative(-0.56f, -3.77f, -1.48f, -5.19f)
            close()
            moveTo(15.71f, 7.71f)
            lineTo(10f, 2f)
            horizontalLineTo(9f)
            verticalLineToRelative(7.59f)
            lineTo(4.41f, 5f)
            lineTo(3f, 6.41f)
            lineTo(8.59f, 12f)
            lineTo(3f, 17.59f)
            lineTo(4.41f, 19f)
            lineTo(9f, 14.41f)
            verticalLineTo(22f)
            horizontalLineToRelative(1f)
            lineToRelative(5.71f, -5.71f)
            lineToRelative(-4.3f, -4.29f)
            lineToRelative(4.3f, -4.29f)
            close()
            moveTo(11f, 5.83f)
            lineToRelative(1.88f, 1.88f)
            lineTo(11f, 9.59f)
            verticalLineTo(5.83f)
            close()
            moveTo(12.88f, 16.29f)
            lineTo(11f, 18.17f)
            verticalLineToRelative(-3.76f)
            lineToRelative(1.88f, 1.88f)
            close()
        }
    }

    val Usb: ImageVector by lazy {
        icon("Usb") {
            moveTo(15f, 7f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(1f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(-3f)
            verticalLineTo(5f)
            horizontalLineToRelative(2f)
            lineToRelative(-3f, -4f)
            lineToRelative(-3f, 4f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(8f)
            horizontalLineTo(8f)
            verticalLineToRelative(-2.07f)
            curveToRelative(0.7f, -0.37f, 1.2f, -1.08f, 1.2f, -1.93f)
            curveToRelative(0f, -1.21f, -0.99f, -2.2f, -2.2f, -2.2f)
            reflectiveCurveTo(4.8f, 7.79f, 4.8f, 9f)
            curveToRelative(0f, 0.85f, 0.5f, 1.56f, 1.2f, 1.93f)
            verticalLineTo(13f)
            curveToRelative(0f, 1.11f, 0.89f, 2f, 2f, 2f)
            horizontalLineToRelative(3f)
            verticalLineToRelative(3.05f)
            curveToRelative(-0.71f, 0.37f, -1.2f, 1.1f, -1.2f, 1.95f)
            curveToRelative(0f, 1.22f, 0.99f, 2.2f, 2.2f, 2.2f)
            reflectiveCurveToRelative(2.2f, -0.98f, 2.2f, -2.2f)
            curveToRelative(0f, -0.85f, -0.49f, -1.58f, -1.2f, -1.95f)
            verticalLineTo(15f)
            horizontalLineToRelative(3f)
            curveToRelative(1.11f, 0f, 2f, -0.89f, 2f, -2f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(1f)
            verticalLineTo(7f)
            horizontalLineToRelative(-4f)
            close()
        }
    }

    val Straighten: ImageVector by lazy {
        icon("Straighten") {
            moveTo(21f, 6f)
            horizontalLineTo(3f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(8f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(18f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(8f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(21f, 16f)
            horizontalLineTo(3f)
            verticalLineTo(8f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(2f)
            verticalLineTo(8f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(2f)
            verticalLineTo(8f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(2f)
            verticalLineTo(8f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(2f)
            verticalLineTo(8f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(8f)
            close()
        }
    }

    val PanTool: ImageVector by lazy {
        icon("PanTool") {
            moveTo(23f, 5.5f)
            verticalLineTo(20f)
            curveToRelative(0f, 2.2f, -1.8f, 4f, -4f, 4f)
            horizontalLineToRelative(-7.3f)
            curveToRelative(-1.08f, 0f, -2.1f, -0.43f, -2.85f, -1.19f)
            lineTo(1f, 14.83f)
            curveToRelative(0f, 0f, 1.26f, -1.23f, 1.3f, -1.25f)
            curveToRelative(0.22f, -0.19f, 0.49f, -0.29f, 0.79f, -0.29f)
            curveToRelative(0.22f, 0f, 0.42f, 0.06f, 0.6f, 0.16f)
            curveToRelative(0.04f, 0.01f, 4.31f, 2.46f, 4.31f, 2.46f)
            verticalLineTo(4f)
            curveToRelative(0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f)
            reflectiveCurveTo(11f, 3.17f, 11f, 4f)
            verticalLineToRelative(7f)
            horizontalLineToRelative(1f)
            verticalLineTo(1.5f)
            curveToRelative(0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f)
            reflectiveCurveTo(15f, 0.67f, 15f, 1.5f)
            verticalLineTo(11f)
            horizontalLineToRelative(1f)
            verticalLineTo(2.5f)
            curveToRelative(0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f)
            reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
            verticalLineTo(11f)
            horizontalLineToRelative(1f)
            verticalLineTo(5.5f)
            curveToRelative(0f, -0.83f, 0.67f, -1.5f, 1.5f, -1.5f)
            reflectiveCurveToRelative(1.5f, 0.67f, 1.5f, 1.5f)
            close()
        }
    }

    val Description: ImageVector by lazy {
        icon("Description") {
            moveTo(14f, 2f)
            horizontalLineTo(6f)
            curveToRelative(-1.1f, 0f, -1.99f, 0.9f, -1.99f, 2f)
            lineTo(4f, 20f)
            curveToRelative(0f, 1.1f, 0.89f, 2f, 1.99f, 2f)
            horizontalLineTo(18f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineTo(8f)
            lineToRelative(-6f, -6f)
            close()
            moveTo(16f, 18f)
            horizontalLineTo(8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(2f)
            close()
            moveTo(16f, 14f)
            horizontalLineTo(8f)
            verticalLineToRelative(-2f)
            horizontalLineToRelative(8f)
            verticalLineToRelative(2f)
            close()
            moveTo(13f, 9f)
            verticalLineTo(3.5f)
            lineTo(18.5f, 9f)
            horizontalLineTo(13f)
            close()
        }
    }

    val TableChart: ImageVector by lazy {
        icon("TableChart") {
            moveTo(10f, 10.02f)
            horizontalLineToRelative(5f)
            verticalLineTo(21f)
            horizontalLineToRelative(-5f)
            close()
            moveTo(17f, 21f)
            horizontalLineToRelative(3f)
            curveToRelative(1.1f, 0f, 2f, -0.9f, 2f, -2f)
            verticalLineToRelative(-9f)
            horizontalLineToRelative(-5f)
            verticalLineToRelative(11f)
            close()
            moveTo(20f, 3f)
            horizontalLineTo(5f)
            curveToRelative(-1.1f, 0f, -2f, 0.9f, -2f, 2f)
            verticalLineToRelative(3f)
            horizontalLineToRelative(19f)
            verticalLineTo(5f)
            curveToRelative(0f, -1.1f, -0.9f, -2f, -2f, -2f)
            close()
            moveTo(3f, 19f)
            curveToRelative(0f, 1.1f, 0.9f, 2f, 2f, 2f)
            horizontalLineToRelative(3f)
            verticalLineTo(10f)
            horizontalLineTo(3f)
            verticalLineToRelative(9f)
            close()
        }
    }

    val WarningAmber: ImageVector by lazy {
        icon("WarningAmber") {
            moveTo(12f, 5.99f)
            lineTo(19.53f, 19f)
            horizontalLineTo(4.47f)
            lineTo(12f, 5.99f)
            moveTo(12f, 2f)
            lineTo(1f, 21f)
            horizontalLineToRelative(22f)
            lineTo(12f, 2f)
            close()
            moveTo(13f, 16f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(2f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-2f)
            close()
            moveTo(13f, 10f)
            horizontalLineToRelative(-2f)
            verticalLineToRelative(4f)
            horizontalLineToRelative(2f)
            verticalLineToRelative(-4f)
            close()
        }
    }

    private inline fun icon(
        name: String,
        block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.Black), pathBuilder = block)
    }.build()
}
