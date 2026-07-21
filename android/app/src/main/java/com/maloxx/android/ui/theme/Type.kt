package com.maloxx.android.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val MeloTypography = Typography(
    displayLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, color = OnBackground),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = OnBackground),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = OnBackground),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = OnBackground),
    bodyLarge = TextStyle(fontSize = 16.sp, color = OnBackground),
    bodyMedium = TextStyle(fontSize = 14.sp, color = OnBackground),
    bodySmall = TextStyle(fontSize = 12.sp, color = OnSurfaceMuted),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = OnBackground),
    labelSmall = TextStyle(fontSize = 11.sp, color = OnSurfaceDim)
)
