package com.maxai.jarvis.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes

val Shapes = Shapes(
    extraSmall = RoundedCornerShape(MaxRadii.inner),
    small = RoundedCornerShape(MaxRadii.control),
    medium = RoundedCornerShape(MaxRadii.group),
    large = RoundedCornerShape(MaxRadii.sheet),
    extraLarge = RoundedCornerShape(MaxRadii.pill)
)
