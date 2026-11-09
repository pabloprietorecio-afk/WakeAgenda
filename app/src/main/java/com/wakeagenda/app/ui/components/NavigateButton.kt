package com.wakeagenda.app.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.wakeagenda.app.i18n.tr
import com.wakeagenda.app.ui.theme.BlueLight
import com.wakeagenda.app.ui.theme.BlueSoft
import com.wakeagenda.app.ui.theme.BlueViolet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Destino para las apps de mapas: el texto de la dirección y, si se conocen, sus coordenadas. */
data class NavDestination(val label: String, val latitude: Double?, val longitude: Double?) {
    val isEmpty: Boolean get() = label.isBlank() && (latitude == null || longitude == null)

    /** Si la «dirección» es en realidad una página web (https://…, www.…, catawiki.com/…), su enlace; si no, null. */
    val webUrl: String? get() = asWebUrl(label)

    companion object {
        private val SCHEME = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
        private val WWW = Regex("^www\\.\\S+\\.\\S+$", RegexOption.IGNORE_CASE)
        private val DOMAIN = Regex("^[a-z0-9-]+(\\.[a-z0-9-]+)*\\.[a-z]{2,}(/\\S*)?$", RegexOption.IGNORE_CASE)

        fun asWebUrl(text: String): String? {
            val t = text.trim()
            if (t.isEmpty() || t.any { it.isWhitespace() }) return null
            return when {
                SCHEME.matches(t) -> t
                WWW.matches(t) || DOMAIN.matches(t) -> "https://$t"
                else -> null
            }
        }
    }
}

/** App instalada capaz de abrir un destino (Google Maps, Waze, Here, Petal Maps…). */
data class NavApp(val packageName: String, val label: String, val icon: ImageBitmap?)

/**
 * Apps de mapas instaladas y cómo abrir en cada una el destino. Google Maps y Waze reciben sus propios enlaces
 * (Maps URLs y Waze deep links); el resto, el estándar `geo:` que entiende cualquier app de mapas.
 */
object NavigationApps {
    const val GOOGLE_MAPS = "com.google.android.apps.maps"
    const val WAZE = "com.waze"

    /** Paquetes de las apps de mapas instaladas: Google Maps y Waze primero, el resto por orden alfabético. */
    @Suppress("DEPRECATION")
    fun installedPackages(context: Context): List<String> {
        val pm = context.packageManager
        val geo = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode("Madrid")))
        val packages = LinkedHashSet<String>()
        listOf(GOOGLE_MAPS, WAZE).forEach { pkg -> if (isInstalled(pm, pkg)) packages += pkg }
        runCatching { pm.queryIntentActivities(geo, PackageManager.MATCH_DEFAULT_ONLY) }.getOrDefault(emptyList())
            .mapNotNull { it.activityInfo?.packageName }
            .filter { it != context.packageName }
            .sorted()
            .forEach { packages += it }
        return packages.toList()
    }

    /** Las mismas apps con su nombre e icono, para la hoja de elección. */
    fun installed(context: Context): List<NavApp> {
        val pm = context.packageManager
        return installedPackages(context).mapNotNull { pkg ->
            val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull() ?: return@mapNotNull null
            if (!info.enabled) return@mapNotNull null
            val icon = runCatching { pm.getApplicationIcon(info).toBitmap(144, 144).asImageBitmap() }.getOrNull()
            NavApp(pkg, pm.getApplicationLabel(info).toString(), icon)
        }
    }

    private fun isInstalled(pm: PackageManager, pkg: String): Boolean =
        runCatching { pm.getApplicationInfo(pkg, 0).enabled }.getOrDefault(false)

    private fun coords(d: NavDestination): String? =
        if (d.latitude != null && d.longitude != null) String.format(Locale.US, "%.6f,%.6f", d.latitude, d.longitude) else null

    /** Enlace universal de Google Maps con la ruta al destino (abre la app o, sin ella, la web). */
    private fun googleMapsUrl(d: NavDestination): Uri {
        val target = d.label.trim().ifBlank { coords(d).orEmpty() }
        return Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + Uri.encode(target))
    }

    fun intentFor(packageName: String?, d: NavDestination): Intent = when (packageName) {
        GOOGLE_MAPS -> Intent(Intent.ACTION_VIEW, googleMapsUrl(d)).setPackage(GOOGLE_MAPS)
        WAZE -> {
            val params = buildList {
                if (d.label.isNotBlank()) add("q=" + Uri.encode(d.label.trim()))
                coords(d)?.let { add("ll=" + Uri.encode(it)) }
                add("navigate=yes")
            }
            Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?" + params.joinToString("&"))).setPackage(WAZE)
        }
        null -> Intent(Intent.ACTION_VIEW, googleMapsUrl(d))
        else -> Intent(Intent.ACTION_VIEW, geoUri(d)).setPackage(packageName)
    }

    private fun geoUri(d: NavDestination): Uri {
        val c = coords(d)
        return if (c != null) {
            val label = d.label.trim().replace("(", " ").replace(")", " ")
            Uri.parse("geo:$c?q=" + Uri.encode(if (label.isBlank()) c else "$c($label)"))
        } else {
            Uri.parse("geo:0,0?q=" + Uri.encode(d.label.trim()))
        }
    }

    /**
     * Abre el destino en [packageName] (o en la web si es null). Si esa app no lo acepta, prueba con `geo:` y luego la web.
     * Desde el aviso sobre la pantalla de bloqueo, primero se pide desbloquear el móvil.
     */
    fun open(context: Context, packageName: String?, d: NavDestination) {
        val activity = context.unwrapActivity()
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (activity != null && keyguard?.isKeyguardLocked == true) {
            keyguard.requestDismissKeyguard(activity, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = launch(context, packageName, d)
            })
            return
        }
        launch(context, packageName, d)
    }

    /**
     * Abre la app de mapas tal cual, en su pantalla principal (sin destino): es lo que hace el botón «Mapas» de Ocio.
     * Con [packageName] null, o si esa app ya no se puede abrir, Google Maps en el navegador.
     */
    fun openApp(context: Context, packageName: String?) {
        val attempts = listOfNotNull(
            packageName?.let { runCatching { context.packageManager.getLaunchIntentForPackage(it) }.getOrNull() },
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps")),
        )
        for (intent in attempts) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: ActivityNotFoundException) {
                // Se prueba la siguiente forma de abrirlo.
            } catch (e: SecurityException) {
                // Idem.
            }
        }
    }

    private fun Context.unwrapActivity(): Activity? {
        var c: Context? = this
        while (c is ContextWrapper) {
            if (c is Activity) return c
            c = c.baseContext
        }
        return null
    }

    private fun launch(context: Context, packageName: String?, d: NavDestination) {
        // Si lo escrito es una página web, se abre en el navegador en vez de buscarla en un mapa.
        val web = d.webUrl
        val attempts = if (web != null) listOf(Intent(Intent.ACTION_VIEW, Uri.parse(web))) else listOfNotNull(
            intentFor(packageName, d),
            packageName?.let { Intent(Intent.ACTION_VIEW, geoUri(d)).setPackage(it) },
            Intent(Intent.ACTION_VIEW, googleMapsUrl(d)),
        )
        for (intent in attempts) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return
            } catch (e: ActivityNotFoundException) {
                // Se prueba la siguiente forma de abrirlo.
            } catch (e: SecurityException) {
                // Idem.
            }
        }
    }
}

/**
 * Botón cuadrado con una brújula para ir al destino. Si hay una sola app de mapas la abre directamente;
 * con varias, muestra una hoja grande para elegir (Google Maps y Waze primero).
 */
@Composable
fun NavigateButton(
    destination: NavDestination,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
) {
    val context = LocalContext.current
    var chooser by rememberSaveable { mutableStateOf(false) }
    val enabled = !destination.isEmpty
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "navigateScale",
    )
    val shape = RoundedCornerShape(22.dp)
    val glow = Color(0x662F7BF5)
    val description = tr(
        "Cómo llegar: abrir en Google Maps, Waze u otra app",
        "Get directions: open in Google Maps, Waze or another app",
        "Itinéraire : ouvrir dans Google Maps, Waze ou une autre app",
        "Route: in Google Maps, Waze oder einer anderen App öffnen",
        "Indicazioni: apri in Google Maps, Waze o un’altra app",
        "経路を調べる：Google マップ、Waze などで開く",
    )
    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .alpha(if (enabled) 1f else 0.4f)
            .shadow(if (enabled) 10.dp else 0.dp, shape, ambientColor = glow, spotColor = glow)
            .clip(shape)
            .background(Brush.linearGradient(listOf(BlueLight, BlueViolet)))
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = description,
            ) {
                val apps = if (destination.webUrl != null) emptyList() else NavigationApps.installedPackages(context)
                if (destination.webUrl != null) NavigationApps.open(context, null, destination)
                else if (apps.size == 1) NavigationApps.open(context, apps.first(), destination)
                else chooser = true
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Explore, contentDescription = description, tint = Color.White, modifier = Modifier.size(size * 0.44f))
            Text(
                tr("Ir", "Go", "Aller", "Los", "Vai", "行く"),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
    if (chooser) {
        NavigationChooserSheet(destination = destination, onDismiss = { chooser = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NavigationChooserSheet(destination: NavDestination, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val apps by produceState<List<NavApp>?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { NavigationApps.installed(context) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Rounded.Explore, tint = BlueLight, background = BlueSoft, size = 48.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("Cómo llegar", "Get directions", "Itinéraire", "Route", "Indicazioni", "経路を調べる"),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        destination.label.ifBlank { tr("Destino del evento", "Event destination", "Destination de l’événement", "Ziel des Termins", "Destinazione dell’evento", "予定の目的地") },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                tr(
                    "¿Con qué app quieres ir?",
                    "Which app do you want to use?",
                    "Avec quelle app veux-tu y aller ?",
                    "Mit welcher App möchtest du fahren?",
                    "Con quale app vuoi andarci?",
                    "どのアプリを使いますか？",
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 6.dp),
            )
            val list = apps
            when {
                list == null -> Spacer(Modifier.size(72.dp))
                list.isEmpty() -> AppRow(
                    label = tr(
                        "Google Maps en el navegador",
                        "Google Maps in the browser",
                        "Google Maps dans le navigateur",
                        "Google Maps im Browser",
                        "Google Maps nel browser",
                        "ブラウザ版 Google マップ",
                    ),
                    icon = null,
                    onClick = {
                        onDismiss()
                        NavigationApps.open(context, null, destination)
                    },
                )
                else -> list.forEach { app ->
                    AppRow(label = app.label, icon = app.icon) {
                        onDismiss()
                        NavigationApps.open(context, app.packageName, destination)
                    }
                }
            }
        }
    }
}

/** Fila grande de una app de mapas: icono, nombre y una flecha (o una marca si es la elegida, [selected]). */
@Composable
internal fun AppRow(label: String, icon: ImageBitmap?, selected: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(BlueSoft)
            .then(if (selected) Modifier.border(2.dp, BlueLight, RoundedCornerShape(22.dp)) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(icon, contentDescription = null, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)))
        } else {
            IconBadge(Icons.Rounded.Public, tint = BlueLight, background = MaterialTheme.colorScheme.surface, size = 48.dp)
        }
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = tr("Elegida", "Selected", "Choisie", "Ausgewählt", "Scelta", "選択中"),
                tint = BlueLight,
                modifier = Modifier.size(28.dp),
            )
        } else {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
