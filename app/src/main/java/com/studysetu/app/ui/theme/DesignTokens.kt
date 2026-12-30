package com.studysetu.app.ui.theme

import androidx.compose.ui.unit.dp

/**
 * StudySetu spacing scale — strictly 8 / 16 / 24 dp everywhere.
 */
object StudySpacing {
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val bottomBarClearance = 88.dp
}

/**
 * StudySetu v16 Blueprint corner radius tokens — crisp 4dp across cards, chips, buttons, media, and dialogs.
 */
object StudyRadius {
    val badge = 4.dp
    val media = 4.dp
    val card = 4.dp
    val control = 4.dp
    val dialog = 4.dp
    val bar = 2.dp
}

/**
 * StudySetu media sizing tokens — consistent ratios across all screens.
 */
object StudyMedia {
    const val previewAspectRatio = 16f / 9f
    const val thumbnailAspectRatio = 1f
    val thumbnailSize = 48.dp
}

/**
 * StudySetu v16 Blueprint architectural grid constants.
 */
object StudyBlueprint {
    val gridCellSize = 60.dp
    val gridLineWidth = 1.dp
    val borderWidth = 1.dp
}
