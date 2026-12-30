package com.studysetu.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes

// Unified corner radius scale across StudySetu (v15 rule 8)
val StudySetuShapes = Shapes(
    small = RoundedCornerShape(StudyRadius.badge),
    medium = RoundedCornerShape(StudyRadius.card),
    large = RoundedCornerShape(StudyRadius.dialog),
    extraLarge = RoundedCornerShape(StudyRadius.dialog)
)
