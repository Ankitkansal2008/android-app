package com.studysetu.app.ui.theme

import androidx.compose.ui.unit.dp

/**
 * StudySetu v15 spacing scale — strictly 8 / 16 / 24 dp everywhere.
 */
object StudySpacing {
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val bottomBarClearance = 88.dp
}

/**
 * StudySetu v15 corner radius tokens — unified across cards, badges, media, and dialogs.
 */
object StudyRadius {
    val badge = 8.dp
    val media = 8.dp
    val card = 12.dp
    val control = 12.dp
    val dialog = 16.dp
    val bar = 4.dp
}

/**
 * StudySetu v15 media sizing tokens — consistent ratios across all screens.
 */
object StudyMedia {
    const val previewAspectRatio = 16f / 9f
    const val thumbnailAspectRatio = 1f
    val thumbnailSize = 48.dp
}
