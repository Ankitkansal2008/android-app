package com.studysetu.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes

// StudySetu v16 Blueprint: crisp 4dp corner radius across cards, chips, buttons, and dialogs
val StudySetuShapes = Shapes(
    extraSmall = RoundedCornerShape(StudyRadius.badge),
    small = RoundedCornerShape(StudyRadius.control),
    medium = RoundedCornerShape(StudyRadius.card),
    large = RoundedCornerShape(StudyRadius.dialog),
    extraLarge = RoundedCornerShape(StudyRadius.dialog)
)
