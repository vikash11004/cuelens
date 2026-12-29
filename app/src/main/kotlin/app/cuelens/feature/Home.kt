package app.cuelens.feature

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.cuelens.Destination
import app.cuelens.R
import app.cuelens.core.Space

@Composable
fun Brand(settings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                append(stringResource(R.string.app_name))
                withStyle(SpanStyle(color = Color(0xFFE5484D))) { append(".") }
            },
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
        )
        IconButton(onClick = settings, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.settings), stringResource(R.string.settings))
        }
    }
}

@Composable
fun Header(target: Destination, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = back, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.back), stringResource(R.string.back))
        }
        Text(stringResource(target.title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun Group(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(
            stringResource(title), Modifier.padding(start = Space.xs).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
            Column(content = content)
        }
    }
}

@Composable
fun HomeRows(items: List<Destination>, open: (Destination) -> Unit) {
    items.forEachIndexed { index, item ->
        val available = item != Destination.Library
        val action = stringResource(when (item) {
            Destination.Camera -> R.string.open_camera
            Destination.Prompter -> R.string.open_prompt
            Destination.Combined -> R.string.open_combined
            Destination.Scripts -> R.string.open_scripts
            Destination.Pairing -> R.string.open_studio
            else -> R.string.details
        })
        if (index > 0) HorizontalDivider(Modifier.padding(start = 56.dp))
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = action) { open(item) }
                .padding(Space.md),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(item.icon), contentDescription = null)
            Column(Modifier.weight(1f)) {
                Text(stringResource(item.title), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (available) action else stringResource(R.string.unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!available) Icon(
                painterResource(R.drawable.info), contentDescription = null, modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
