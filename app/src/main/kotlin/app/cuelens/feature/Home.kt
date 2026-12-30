package app.cuelens.feature

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cuelens.Destination
import app.cuelens.R
import app.cuelens.core.*

@Composable
private fun Modifier.press(label: String, action: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .972f else 1f, tween(Motion.QUICK), label = "Press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(source, LocalIndication.current, role = Role.Button, onClickLabel = label, onClick = action)
}

@Composable
fun Brand(settings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.crescent), null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.app_name),
            Modifier.weight(1f).padding(start = 7.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineLarge, letterSpacing = (-1.7).sp)
        IconButton(onClick = settings, modifier = Modifier.size(48.dp).glass(CircleShape)) {
            Icon(painterResource(R.drawable.settings), stringResource(R.string.settings))
        }
    }
}

@Composable
fun Header(target: Destination, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        IconButton(onClick = back, modifier = Modifier.size(48.dp).glass(CircleShape)) {
            Icon(painterResource(R.drawable.back), stringResource(R.string.back))
        }
        Text(stringResource(target.title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun Group(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(title), Modifier.padding(start = 3.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge)
        Column(Modifier.fillMaxWidth().glass().padding(vertical = 4.dp), content = content)
    }
}

@Composable
internal fun ModeSymbol(icon: Int, from: Color, to: Color, large: Boolean = false) {
    val shape = RoundedCornerShape(if (large) 15.dp else 11.dp)
    Box(Modifier.size(if (large) 48.dp else 36.dp)
        .shadow(6.dp, shape, ambientColor = to, spotColor = to)
        .background(Brush.linearGradient(listOf(from, to)))
        .border(1.dp, Color.White.copy(.26f), shape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(if (large) 28.dp else 22.dp), tint = Color.White)
    }
}

@Composable
fun StudioModes(open: (Destination) -> Unit) {
    val short = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() < 510.dp }
    Column(verticalArrangement = Arrangement.spacedBy(if (short) 10.dp else 14.dp)) {
        val shape = MaterialTheme.shapes.extraLarge
        BoxWithConstraints(Modifier.fillMaxWidth().shadow(12.dp, shape, spotColor = Color(0xFF2B327C))
            .background(Color(0xFF090F34)).press(stringResource(R.string.open_combined)) { open(Destination.Combined) }) {
            Image(painterResource(R.drawable.moonrise), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop,
                alignment = Alignment.CenterEnd)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to Color(0xBE060A26), .42f to Color(0x65060A26), .69f to Color.Transparent)))
            Column(Modifier.heightIn(min = if (short) 158.dp else (maxWidth * .6f).coerceIn(210.dp, 392.dp))
                .padding(horizontal = 22.dp, vertical = if (short) 12.dp else 21.dp), verticalArrangement = Arrangement.SpaceBetween) {
                if (!short) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(painterResource(R.drawable.combined), null, Modifier.size(20.dp), tint = Color.White)
                    Text(stringResource(R.string.studio_label).uppercase(), style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.7.sp, color = Color.White)
                }
                Text(stringResource(R.string.combined), Modifier.widthIn(max = this@BoxWithConstraints.maxWidth * .56f).padding(vertical = if (short) 3.dp else 13.dp),
                    style = if (!short && this@BoxWithConstraints.maxWidth > 402.dp) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineMedium,
                    color = Color.White)
                Row(Modifier.clip(CircleShape).background(Color.White.copy(.94f))
                    .padding(horizontal = 17.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.studio_cta), Modifier.weight(1f, fill = false),
                        color = Color(0xFF101635), style = MaterialTheme.typography.labelLarge)
                    Icon(painterResource(R.drawable.forward), null, Modifier.size(17.dp), tint = Color(0xFF101635))
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val stacked = maxWidth < 310.dp * LocalDensity.current.fontScale
            val items = listOf(Destination.Camera, Destination.Prompter)
            if (stacked) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items.forEach { ModeTile(it, short, Modifier.fillMaxWidth(), open) }
            } else Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items.forEach { ModeTile(it, short, Modifier.weight(1f).fillMaxHeight(), open) }
            }
        }
    }
}

@Composable
private fun ModeTile(item: Destination, short: Boolean, modifier: Modifier, open: (Destination) -> Unit) {
    val camera = item == Destination.Camera
    if (short) {
        Row(modifier.glass().clickable(role = Role.Button) { open(item) }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (camera) ModeSymbol(item.icon, Color(0xFF57BDFF), Color(0xFF1550F9))
            else ModeSymbol(item.icon, Color(0xFFBB87FF), Color(0xFF6832E6))
            Text(stringResource(item.title), style = MaterialTheme.typography.labelLarge)
        }
        return
    }
    Column(modifier.glass().press(stringResource(if (camera) R.string.open_camera else R.string.open_prompt)) {
        open(item)
    }.padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (camera) ModeSymbol(item.icon, Color(0xFF57BDFF), Color(0xFF1550F9), true)
            else ModeSymbol(item.icon, Color(0xFFBB87FF), Color(0xFF6832E6), true)
            Icon(painterResource(R.drawable.diagonal), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(item.title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(if (camera) R.string.solo_capture else R.string.solo_reader),
            Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Workspace(open: (Destination) -> Unit) {
    val size = LocalWindowInfo.current.containerSize
    val roomy = with(LocalDensity.current) { size.width.toDp() >= 900.dp && size.height.toDp() >= 600.dp }
    Group(R.string.workspace) {
        listOf(Destination.Scripts, Destination.Pairing, Destination.Library).forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(Modifier.padding(start = 68.dp), thickness = .5.dp)
            val detail = when (item) {
                Destination.Scripts -> R.string.open_scripts
                Destination.Pairing -> R.string.open_studio
                else -> R.string.unavailable
            }
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(item) }
                .padding(horizontal = if (roomy) 24.dp else 16.dp, vertical = if (roomy) 30.dp else 13.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                when (item) {
                    Destination.Scripts -> ModeSymbol(item.icon, Color(0xFFFFAC5B), Color(0xFFFF583B))
                    Destination.Pairing -> ModeSymbol(item.icon, Color(0xFF2ED1BC), Color(0xFF008DAB))
                    else -> ModeSymbol(item.icon, Color(0xFF949BB5), Color(0xFF515976))
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(item.title), style = if (roomy) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
                    Text(stringResource(detail), style = if (roomy) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Icon(painterResource(if (item == Destination.Library) R.drawable.info else R.drawable.next),
                    null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun LibraryNotice() {
    Column(Modifier.fillMaxWidth().glass().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ModeSymbol(R.drawable.library, Color(0xFF949BB5), Color(0xFF515976), true)
        Text(stringResource(R.string.unavailable), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.missing, stringResource(R.string.library)))
    }
}
