package com.focusguard.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.focusguard.decision.UnlockPattern

/**
 * Patrón de 3×3 que se marca tocando los puntos en orden, sin arrastrar: así sirve igual con TalkBack. No enseña el orden de lo ya marcado.
 */
@Composable
fun PatternPad(label: String, dots: List<Int>, onChange: (List<Int>) -> Unit, modifier: Modifier = Modifier, error: String? = null) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        repeat(UnlockPattern.SIDE) { row ->
            Row {
                repeat(UnlockPattern.SIDE) { column ->
                    val dot = row * UnlockPattern.SIDE + column
                    val marked = dot in dots
                    Box(
                        Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .toggleable(value = marked, role = Role.Checkbox, onValueChange = { if (!marked) onChange(dots + dot) })
                            .semantics { contentDescription = "Punto fila ${row + 1}, columna ${column + 1}" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(if (marked) 28.dp else 20.dp)
                                .background(if (marked) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                                .border(2.dp, if (marked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                        )
                    }
                }
            }
        }
        Text(
            error ?: "Puntos marcados: ${dots.size}",
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        TextButton(onClick = { onChange(emptyList()) }, enabled = dots.isNotEmpty()) { Text("Borrar patrón") }
    }
}
