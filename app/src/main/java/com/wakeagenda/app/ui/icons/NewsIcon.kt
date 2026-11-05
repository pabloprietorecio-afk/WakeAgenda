package com.wakeagenda.app.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Icono propio de Noticias: periódico con titular, foto, columnas de texto y la hoja de detrás asomando. El de
 * Material («Newspaper») se confundía con un calendario a tamaño pequeño.
 */
val NewsIcon: ImageVector by lazy {
    ImageVector.Builder(name = "WakeNews", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(
            pathData = addPathNodes(
                "M4,4 H16.5 A2,2 0 0 1 18.5,6 V7.5 H20.5 A1.5,1.5 0 0 1 22,9 V18 A2,2 0 0 1 20,20 H4 A2,2 0 0 1 2,18 V6 A2,2 0 0 1 4,4 Z " +
                    "M18.5,9 V18 A0.7,0.7 0 0 0 19.9,18 V9 Z " +
                    "M4.8,6.6 H16 V8.6 H4.8 Z " +
                    "M4.8,10.4 H9.6 V15.2 H4.8 Z " +
                    "M11,10.4 H16 V11.5 H11 Z M11,12.25 H16 V13.35 H11 Z M11,14.1 H16 V15.2 H11 Z " +
                    "M4.8,16.6 H16 V17.7 H4.8 Z",
            ),
            pathFillType = PathFillType.EvenOdd,
            fill = SolidColor(Color.Black),
        )
        .build()
}
