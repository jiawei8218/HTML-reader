package com.example.htmlreader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** material-icons-core 未包含的少量线性/实心小图标，避免为几个图标引入整套 extended 包 */
internal object AppIcons {
    val Grid: ImageVector by lazy {
        vectorOf(
            "GridView",
            roundRect(3.4f, 3.4f, 7.2f, 7.2f, 2f) +
                roundRect(13.4f, 3.4f, 7.2f, 7.2f, 2f) +
                roundRect(3.4f, 13.4f, 7.2f, 7.2f, 2f) +
                roundRect(13.4f, 13.4f, 7.2f, 7.2f, 2f),
        )
    }

    val FileList: ImageVector by lazy {
        vectorOf(
            "FileList",
            roundRect(3.2f, 4.8f, 3f, 3f, 0.9f) +
                roundRect(8.6f, 5f, 12.2f, 2.6f, 1.3f) +
                roundRect(3.2f, 10.5f, 3f, 3f, 0.9f) +
                roundRect(8.6f, 10.7f, 12.2f, 2.6f, 1.3f) +
                roundRect(3.2f, 16.2f, 3f, 3f, 0.9f) +
                roundRect(8.6f, 16.4f, 12.2f, 2.6f, 1.3f),
        )
    }

    val WeChat: ImageVector by lazy {
        val backBubble =
            "M16.3,2.8 C19.6,2.8 22.2,4.7 22.2,7.3 C22.2,9.2 20.8,10.6 18.8,11.2 L19.6,13.3 L16.8,11.9 C16.6,11.9 16.5,11.9 16.3,11.9 C13,11.9 10.4,10 10.4,7.3 C10.4,4.7 13,2.8 16.3,2.8 Z " +
                circle(14.5f, 6.5f, 0.85f) + circle(18f, 6.5f, 0.85f)
        val frontBubble =
            "M8.2,12.3 C11.6,12.3 14.5,14.2 14.5,16.9 C14.5,19.6 11.6,21.4 8.2,21.4 C7.5,21.4 6.8,21.3 6.2,21.2 L3.6,22.4 L4.2,20.3 C2.4,19.4 1.2,18.2 1.2,16.9 C1.2,14.2 4.8,12.3 8.2,12.3 Z " +
                circle(6f, 16.2f, 0.85f) + circle(9.7f, 16.2f, 0.85f)
        ImageVector.Builder(
            name = "WeChat",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(pathData = addPathNodes(backBubble), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd)
            addPath(pathData = addPathNodes(frontBubble), fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd)
        }.build()
    }

    private fun circle(cx: Float, cy: Float, r: Float): String =
        "M${cx - r},$cy a$r,$r 0 1,0 ${2 * r},0 a$r,$r 0 1,0 ${-2 * r},0 Z "

    private fun vectorOf(name: String, pathData: String): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = addPathNodes(pathData),
                fill = SolidColor(Color.Black),
            )
        }.build()
}

private fun roundRect(x: Float, y: Float, w: Float, h: Float, r: Float): String {
    val right = x + w
    val bottom = y + h
    return "M${x + r},$y H${right - r} Q$right,$y $right,${y + r} " +
        "V${bottom - r} Q$right,$bottom ${right - r},$bottom " +
        "H${x + r} Q$x,$bottom $x,${bottom - r} " +
        "V${y + r} Q$x,$y ${x + r},$y Z "
}
