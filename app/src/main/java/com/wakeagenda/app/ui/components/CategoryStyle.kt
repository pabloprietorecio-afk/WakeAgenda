package com.wakeagenda.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Work
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.wakeagenda.app.domain.model.EventCategory
import com.wakeagenda.app.ui.theme.Amber
import com.wakeagenda.app.ui.theme.AmberSoft
import com.wakeagenda.app.ui.theme.Blue
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.Cyan
import com.wakeagenda.app.ui.theme.CyanSoft
import com.wakeagenda.app.ui.theme.Green
import com.wakeagenda.app.ui.theme.GreenSoft
import com.wakeagenda.app.ui.theme.Orange
import com.wakeagenda.app.ui.theme.OrangeSoft
import com.wakeagenda.app.ui.theme.Pink
import com.wakeagenda.app.ui.theme.PinkSoft
import com.wakeagenda.app.ui.theme.Violet
import com.wakeagenda.app.ui.theme.VioletSoft

data class CategoryStyle(val icon: ImageVector, val soft: Color, val accent: Color)

@Composable
fun EventCategory.style(): CategoryStyle = when (this) {
    EventCategory.PERSONAL -> CategoryStyle(Icons.Rounded.Person, BlueSoft, Blue)
    EventCategory.WORK -> CategoryStyle(Icons.Rounded.Work, VioletSoft, Violet)
    EventCategory.HEALTH -> CategoryStyle(Icons.Rounded.Favorite, PinkSoft, Pink)
    EventCategory.TRAVEL -> CategoryStyle(Icons.Rounded.Flight, OrangeSoft, Orange)
    EventCategory.STUDIES -> CategoryStyle(Icons.Rounded.School, CyanSoft, Cyan)
    EventCategory.FAMILY -> CategoryStyle(Icons.Rounded.Groups, GreenSoft, Green)
    EventCategory.BIRTHDAY -> CategoryStyle(Icons.Rounded.Cake, AmberSoft, Amber)
    EventCategory.ANNIVERSARY -> CategoryStyle(Icons.Rounded.Celebration, PinkSoft, Pink)
}
