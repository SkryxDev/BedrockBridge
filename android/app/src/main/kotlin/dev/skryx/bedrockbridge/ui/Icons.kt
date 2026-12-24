package dev.skryx.bedrockbridge.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/** The app's icons, all on a grid of 24 and with the same rounded strokes. */
object Icons {
    val Plus = stroke("M12 4v16M4 12h16")
    val Close = stroke("M5 5l14 14M19 5L5 19")
    val Back = stroke("M15 4l-8 8 8 8")
    val Forward = stroke("M9 5l7 7-7 7", 2.6f)
    val External = stroke("M6 18L18 6M8.500 6H18v9.500", 2.6f)
    val Check = stroke("M4.500 12.500l5 5L19.500 7", 3.4f)
    val Pencil = stroke("M4.500 19.500l1-4.500L16 4.500a2.120 2.120 0 0 1 3 0l.500.500a2.120 2.120 0 0 1 0 3L9 18.500z", 2.2f)
    val Picture = stroke("M6 4.500h12a2.500 2.500 0 0 1 2.500 2.500v10a2.500 2.500 0 0 1-2.500 2.500H6A2.500 2.500 0 0 1 3.500 17V7A2.500 2.500 0 0 1 6 4.500zM4 16.500l4.500-4.500 4 4 2.500-2.500 5 4.500M15.500 9h.010", 2.2f)
    val Share = stroke("M8.300 10.800l7.400-4.200M8.300 13.200l7.400 4.200M8.500 12a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0zM20.500 5.500a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0zM20.500 18.500a2.500 2.500 0 1 1-5 0 2.500 2.500 0 0 1 5 0z", 2.2f)
    val Home = stroke("M4 11.500l8-7 8 7M6.500 9.700v9.800h11V9.700M12 19.500v-5", 2.2f)
    val Trash = stroke("M4.500 7h15M9.500 7V4.500h5V7M6.500 7l.800 12.500h9.400L17.500 7M10.200 11v5M13.800 11v5", 2.2f)
    val Play = fill("M7 4.600v14.800c0 .9 1 1.500 1.800 1l11.600-7.400a1.200 1.200 0 0 0 0-2L8.800 3.600C8 3.100 7 3.700 7 4.600z")

    val Gear = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).run {
        val tooth = addPathNodes("M11.500 1.200h1a1.200 1.200 0 0 1 1.200 1.200v3.800h-3.400V2.400a1.200 1.200 0 0 1 1.200-1.200z")
        for (index in 0 until 8) {
            group(rotate = index * 45f, pivotX = 12f, pivotY = 12f) { addPath(tooth, fill = SolidColor(Color.White)) }
        }
        addPath(
            addPathNodes("M12 4.400a7.600 7.600 0 1 0 0 15.200 7.600 7.600 0 0 0 0-15.200zM12 8.600a3.400 3.400 0 1 1 0 6.800 3.400 3.400 0 0 1 0-6.800z"),
            pathFillType = PathFillType.EvenOdd,
            fill = SolidColor(Color.White),
        )
        build()
    }

    private fun stroke(path: String, width: Float = 3f) =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                addPathNodes(path),
                stroke = SolidColor(Color.White),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()

    private fun fill(path: String) =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(addPathNodes(path), fill = SolidColor(Color.White))
            .build()
}
