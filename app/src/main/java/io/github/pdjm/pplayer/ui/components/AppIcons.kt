package io.github.pdjm.pplayer.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/** Vector icons shared by app screens, tinted by the caller. */
object AppIcons {
    private fun filled(name: String, w: Float, h: Float, vararg paths: String, offsetY: Float = 0f): ImageVector =
        ImageVector.Builder(name, 24.dp, (24f * h / w).dp, w, h).apply {
            group(translationY = offsetY) {
                paths.forEach { addPath(addPathNodes(it), fill = SolidColor(Color.Black), pathFillType = PathFillType.NonZero) }
            }
        }.build()

    private fun stroked(name: String, vararg paths: String, width: Float = 2f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    addPathNodes(it),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    // ---- Navigation ----
    val Live = filled("live", 178.78f, 160.5f, "M178.78,123.43V0H0v123.43h75.62v17.08H30.14v20h110.97v-20h-45.49v-17.08h83.16ZM20,20s28.47,79.4,138.78,83.43H20V20Z")
    val Settings = filled(
        "settings", 172.7f, 172.29f,
        "M151.96,78.7l20.74-12.14-11.08-26.55-23.38,5.28c-1.54-1.95-3.19-3.84-4.98-5.65-1.98-2-4.06-3.82-6.22-5.51l5.87-23.47L106.19.01l-12.64,20.49c-5.23-.57-10.51-.52-15.73.16L65.14,0l-26.3,11.64,5.79,23.31c-1.64,1.34-3.23,2.76-4.76,4.28-2.03,2.01-3.88,4.12-5.59,6.31l-23.48-5.72L.3,66.61l20.39,12.41c-.51,4.73-.5,9.5,0,14.24L0,105.4l11.11,26.54,23.11-5.25c1.61,2.06,3.33,4.05,5.22,5.95,1.95,1.97,4.01,3.77,6.13,5.45l-5.78,23.13,26.72,10.64,12.39-20.09c4.92.55,9.89.55,14.81,0l12.02,20.52,26.55-11.08-5.21-23.06c2-1.57,3.94-3.25,5.79-5.09,1.69-1.68,3.27-3.43,4.75-5.24l23,6.28,11.22-26.49-19.98-12.92c.69-5.3.73-10.67.13-15.98ZM86.35,126.61c-22.35,0-40.46-18.12-40.46-40.46s18.12-40.46,40.46-40.46,40.46,18.12,40.46,40.46-18.12,40.46-40.46,40.46Z",
    )
    val Search = filled(
        "search", 190.69f, 190.55f,
        "M71.96,0C32.28,0,0,32.28,0,71.96s32.28,71.96,71.96,71.96,71.96-32.28,71.96-71.96S111.64,0,71.96,0ZM71.96,123.92c-28.65,0-51.96-23.31-51.96-51.96s23.31-51.96,51.96-51.96,51.96,23.31,51.96,51.96-23.31,51.96-51.96,51.96Z",
        "M123.85,137.86L138.00,123.72L190.69,176.41L176.55,190.56Z",
    )

    // ---- Favourites and categories ----
    val Star = filled("star", 188.49f, 179.27f, "M152.49,179.27l-58.25-32.96-58.25,32.96,13.34-65.58L0,68.47l66.49-7.58L94.25,0l27.75,60.9,66.49,7.58-49.34,45.21,13.34,65.58Z")
    val StarOutline: ImageVector = ImageVector.Builder("star_outline", 24.dp, (24f * 179.27f / 188.49f).dp, 188.49f, 179.27f).apply {
        addPath(
            addPathNodes("M152.49,179.27l-58.25-32.96-58.25,32.96,13.34-65.58L0,68.47l66.49-7.58L94.25,0l27.75,60.9,66.49,7.58-49.34,45.21,13.34,65.58ZM94.25,39.64L110.90,76.18L150.79,80.72L121.19,107.85L129.19,147.20L94.24,127.42L59.29,147.20L67.30,107.85L37.70,80.72L77.59,76.17Z"),
            fill = SolidColor(Color.Black), pathFillType = PathFillType.EvenOdd,
        )
    }.build()
    val Pin = filled(
        "pin", 125.76f, 191.46f,
        "M54.28,127.32l-7.08-2.93-7.08-2.93c-.69-.29-1.5.05-1.78.74l-14.93,46.9-4.17,21.69c-.03.37.04.6.18.65.14.06.35-.05.59-.34l12.39-18.29,22.61-43.72c.29-.69-.05-1.5-.74-1.78Z",
        "M107,129.87c5.4-13.04,2.62-26.68-2.48-38.56-1.08-2.52-1.3-5.33-.56-7.98l10.27-42.89c.19-.69.95-1.09,1.61-.81,2.88,1.2,6.22-.18,7.41-3.06l2.08-5.03c1.19-2.88-.17-6.18-3.06-7.38L64.99.43c-2.88-1.19-6.18.17-7.38,3.06l-2.08,5.03c-1.19,2.88.19,6.21,3.07,7.4.67.27.92,1.09.57,1.72l-23.07,37.59c-1.35,2.39-3.49,4.23-6.04,5.24-12.01,4.8-23.71,12.69-29.02,25.51-.92,2.21-2.68,6.08,2.52,8.24,10.31,4.27,85.51,35.42,95.82,39.69,5.21,2.16,6.7-1.83,7.61-4.04Z",
    )
    val ChevronDown = stroked("chevron_down", "M6,9L12,15L18,9")
    val ChevronRight = stroked("chevron_right", "M9,18L15,12L9,6")
    val Close = stroked("close", "M6,6L18,18", "M18,6L6,18")
    val Warning = stroked("warning", "M12,3.5L2.5,20h19Z", "M12,10v4.5", "M12,17.5v0.01")

    // ---- Settings ----
    val Sources = stroked(
        "sources",
        "M4.9,19.1C1,15.2 1,8.8 4.9,4.9",
        "M7.8,16.2c-2.3,-2.3 -2.3,-6.1 0,-8.4",
        "M16.2,7.8c2.3,2.3 2.3,6.1 0,8.4",
        "M19.1,4.9C23,8.8 23,15.2 19.1,19.1",
        "M14,12a2,2 0,1 1,-4 0a2,2 0,1 1,4 0z",
    )
    val About = filled(
        "about", 178.53f, 178.53f,
        "M89.27,0C40.04,0,0,40.04,0,89.27s40.04,89.27,89.27,89.27,89.27-40.04,89.27-89.27S138.49,0,89.27,0ZM89.27,158.53c-38.19,0-69.27-31.07-69.27-69.27S51.07,20,89.27,20s69.27,31.07,69.27,69.27-31.07,69.27-69.27,69.27Z",
        "M79.27,75.81h20v61.38h-20z",
        "M79.27,47.17h20v17.13h-20z",
    )
    val Refresh = stroked("refresh", "M21,12a9,9 0,1 1,-2.64 -6.36", "M21,3v6h-6")

    // ---- Player (Material paths, 24 × 24) ----
    val Play = filled("play", 24f, 24f, "M8 5v14l11-7z")
    val Pause = filled("pause", 24f, 24f, "M6 19h4V5H6v14zm8-14v14h4V5h-4z")
    val VolumeHigh = filled("volume", 24f, 24f, "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z")
    val VolumeMute = filled("mute", 24f, 24f, "M16.5 12c0-1.77-1.02-3.29-2.5-4.03v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51C20.63 14.91 21 13.5 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3L3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06c1.38-.31 2.63-.95 3.69-1.81L19.73 21 21 19.73l-9-9L4.27 3zM12 4L9.91 6.09 12 8.18V4z")
    val AudioSub = filled("audio_sub", 24f, 24f, "M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 14H6l-2 2V4h16v12z", "M7 9h2v2H7zm4 0h2v2h-2zm4 0h2v2h-2z")
    /** Back to the channel watched before (Material "history") */
    val PreviousChannel = filled("previous_channel", 24f, 24f, "M13 3c-4.97 0-9 4.03-9 9H1l3.89 3.89.07.14L9 12H6c0-3.87 3.13-7 7-7s7 3.13 7 7-3.13 7-7 7c-1.93 0-3.68-.79-4.94-2.06l-1.42 1.42C8.27 19.99 10.51 21 13 21c4.97 0 9-4.03 9-9s-4.03-9-9-9zm-1 5v5l4.28 2.54.72-1.21-3.5-2.08V8H12z")
    val Check = filled("check", 24f, 24f, "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z")
    val Tv = filled("tv", 24f, 24f, "M21 3H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h5v2h8v-2h5c1.1 0 1.99-.9 1.99-2L23 5c0-1.1-.9-2-2-2zm0 14H3V5h18v12z")
    val AspectFit = filled("aspect_fit", 960f, 960f, "m136-80-56-56 264-264H160v-80h320v320h-80v-184L136-80Zm344-400v-320h80v184l264-264 56 56-264 264h184v80H480Z", offsetY = 960f)
    val AspectFill = filled("aspect_fill", 960f, 960f, "M120-120v-320h80v184l504-504H520v-80h320v320h-80v-184L256-200h184v80H120Z", offsetY = 960f)
    val More = filled("more", 24f, 24f, "M12 8c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2zm0 2c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2zm0 6c-1.1 0-2 .9-2 2s.9 2 2 2 2-.9 2-2-.9-2-2-2z")
    val FullScreen = filled("full_screen", 24f, 24f, "M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z")
    val FullScreenExit = filled("full_screen_exit", 24f, 24f, "M5 16h3v3h2v-5H5v2zm3-8H5v2h5V5H8v3zm6 11h2v-3h3v-2h-5v5zm2-11V5h-2v5h5V8h-3z")
    val Info = filled("info", 24f, 24f, "M11 7h2v2h-2zm0 4h2v6h-2zm1-9C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm0 18c-4.41 0-8-3.59-8-8s3.59-8 8-8 8 3.59 8 8-3.59 8-8 8z")

    // ---- Navigation and editing (Material paths, 24 × 24) ----
    val Back = filled("back", 24f, 24f, "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z")
    val Reorder = filled("reorder", 24f, 24f, "M3 15h18v-2H3v2zm0 4h18v-2H3v2zm0-8h18V9H3v2zm0-6v2h18V5H3z")
    val MoveUp = filled("move_up", 24f, 24f, "M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z")
    val MoveDown = filled("move_down", 24f, 24f, "M7.41 8.59L12 13.17l4.59-4.58L18 10l-6 6-6-6z")

}
