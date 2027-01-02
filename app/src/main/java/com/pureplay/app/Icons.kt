package com.pureplay.app

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun glyph(name: String, path: String) =
    ImageVector.Builder(name,24.dp,24.dp,24f,24f).apply {
        addPath(addPathNodes(path),pathFillType = PathFillType.EvenOdd,fill = SolidColor(Color.Black))
    }.build()

private val iconBookmark by lazy { glyph("Bookmark","M6 3H18V21L12 17L6 21Z") }
val Icons.Rounded.Bookmark: ImageVector get() = iconBookmark

private val iconBookmarkBorder by lazy { glyph("BookmarkBorder","M5 2H19V22L12 18L5 22ZM7 4V18.6L12 15.8L17 18.6V4Z") }
val Icons.Rounded.BookmarkBorder: ImageVector get() = iconBookmarkBorder

private val iconDeleteOutline by lazy { glyph("DeleteOutline","M5 5H19V7H5ZM9 2H15V4H9ZM6 8H18V21H6ZM8 10V19H16V10Z") }
val Icons.Rounded.DeleteOutline: ImageVector get() = iconDeleteOutline

private val iconExplore by lazy { glyph("Explore","M12 2A10 10 0 1 0 12 22A10 10 0 1 0 12 2ZM17.5 6.5L14 14L6.5 17.5L10 10Z") }
val Icons.Rounded.Explore: ImageVector get() = iconExplore

private val iconFullscreen by lazy { glyph("Fullscreen","M3 3H10V5H5V10H3ZM21 3V10H19V5H14V3ZM3 21V14H5V19H10V21ZM21 21H14V19H19V14H21Z") }
val Icons.Rounded.Fullscreen: ImageVector get() = iconFullscreen

private val iconHistory by lazy { glyph("History","M12 2A10 10 0 1 0 12 22A10 10 0 1 0 12 2ZM12 4A8 8 0 1 1 12 20A8 8 0 1 1 12 4ZM11 6H13V11.5L17 14L16 15.6L11 12.5Z") }
val Icons.Rounded.History: ImageVector get() = iconHistory

private val iconGraphicEq by lazy { glyph("GraphicEq","M2 9H4V15H2ZM6.5 5H8.5V19H6.5ZM11 2H13V22H11ZM15.5 7H17.5V17H15.5ZM20 10H22V14H20Z") }
val Icons.Rounded.GraphicEq: ImageVector get() = iconGraphicEq

private val iconLibraryMusic by lazy { glyph("LibraryMusic","M2 6H4V20H18V22H2ZM6 2H22V18H6ZM15 5V11A2.6 2.6 0 1 0 17 13.4V7H20V5Z") }
val Icons.Rounded.LibraryMusic: ImageVector get() = iconLibraryMusic

private val iconMusicNote by lazy { glyph("MusicNote","M11 3H20V8H14V16A5 5 0 1 1 11 11.4Z") }
val Icons.Rounded.MusicNote: ImageVector get() = iconMusicNote

private val iconOpenInFull by lazy { glyph("OpenInFull","M3 14H5V17.6L17.6 5H14V3H21V10H19V6.4L6.4 19H10V21H3Z") }
val Icons.Rounded.OpenInFull: ImageVector get() = iconOpenInFull

private val iconPause by lazy { glyph("Pause","M5.5 4H10V20H5.5ZM14 4H18.5V20H14Z") }
val Icons.Rounded.Pause: ImageVector get() = iconPause

private val iconPlayCircle by lazy { glyph("PlayCircle","M12 2A10 10 0 1 0 12 22A10 10 0 1 0 12 2ZM10 7L17 12L10 17Z") }
val Icons.Rounded.PlayCircle: ImageVector get() = iconPlayCircle

private val iconRepeat by lazy { glyph("Repeat","M3 6H16V2L21 7L16 12V8H5V12H3ZM21 18H8V22L3 17L8 12V16H19V12H21Z") }
val Icons.Rounded.Repeat: ImageVector get() = iconRepeat

private val iconRepeatOne by lazy { glyph("RepeatOne","M3 4H16V1L21 5L16 9V6H5V10H3ZM21 20H8V23L3 19L8 15V18H19V14H21ZM10 9L13 8V16H11V11H10Z") }
val Icons.Rounded.RepeatOne: ImageVector get() = iconRepeatOne

private val iconShuffle by lazy { glyph("Shuffle","M3 6V4H7L17 17V14L22 18L17 22V19H16L6 6ZM3 18H6L9 14L10.5 15.5L7 20H3ZM13 8L16 5H17V2L22 6L17 10V7L14.5 9.5Z") }
val Icons.Rounded.Shuffle: ImageVector get() = iconShuffle

private val iconSkipNext by lazy { glyph("SkipNext","M5 5L16 12L5 19ZM17 5H20V19H17Z") }
val Icons.Rounded.SkipNext: ImageVector get() = iconSkipNext

private val iconSkipPrevious by lazy { glyph("SkipPrevious","M19 5L8 12L19 19ZM4 5H7V19H4Z") }
val Icons.Rounded.SkipPrevious: ImageVector get() = iconSkipPrevious

private val iconSlowMotionVideo by lazy { glyph("SlowMotionVideo","M10 2H18Q22 2 22 6Q22 9 17 11Q21 11 21 15Q21 18 16 20L11 22H6Q2 22 2 18Q2 15 7 13Q3 13 3 9Q3 6 10 2ZM10 8V16L16 12Z") }
val Icons.Rounded.SlowMotionVideo: ImageVector get() = iconSlowMotionVideo

private val iconSubscriptions by lazy { glyph("Subscriptions","M6 2H18V4H6ZM4 5H20V7H4ZM2 9H22V22H2ZM10 12V19L16 15.5Z") }
val Icons.Rounded.Subscriptions: ImageVector get() = iconSubscriptions

private val iconUnfoldMore by lazy { glyph("UnfoldMore","M12 3L18 9L16.5 10.5L12 6L7.5 10.5L6 9ZM12 21L6 15L7.5 13.5L12 18L16.5 13.5L18 15Z") }
val Icons.Rounded.UnfoldMore: ImageVector get() = iconUnfoldMore
