package com.focusguard.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focusguard.decision.UnlockPattern
import com.focusguard.ui.components.IconBadge
import com.focusguard.ui.components.PatternPad
import com.focusguard.ui.components.PinField
import com.focusguard.ui.components.PrimaryButton
import com.focusguard.ui.icons.FgIcons

/** Puerta de entrada de la app cuando el PIN o el patrón está activado. */
@Composable
fun PinGateScreen(
    usesPattern: Boolean,
    verifyPin: (String) -> Boolean,
    verifyPattern: (List<Int>) -> Boolean,
    onUnlock: () -> Unit,
    onForgot: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var dots by remember { mutableStateOf(emptyList<Int>()) }
    var wrong by remember { mutableStateOf(false) }
    val name = if (usesPattern) "patrón" else "PIN"
    val tryEnter = {
        if (if (usesPattern) verifyPattern(dots) else verifyPin(pin)) {
            onUnlock()
        } else {
            wrong = true
            pin = ""
            dots = emptyList()
        }
    }

    GateColumn {
        IconBadge(FgIcons.Lock, size = 64.dp)
        GateTitle(if (usesPattern) "Marca tu patrón" else "Escribe tu PIN")
        if (usesPattern) {
            PatternPad(
                "Toca los puntos en orden", dots, { dots = it; wrong = false },
                error = if (wrong) "Patrón incorrecto. Prueba otra vez." else null,
            )
        } else {
            PinField("PIN", pin, { pin = it; wrong = false }, error = if (wrong) "PIN incorrecto. Prueba otra vez." else null)
        }
        PrimaryButton(
            "Entrar", tryEnter, Modifier.fillMaxWidth(),
            enabled = if (usesPattern) dots.size >= UnlockPattern.MIN_DOTS else pin.length >= 4,
        )
        TextButton(onClick = onForgot) { Text("He olvidado mi $name") }
    }
}

/** La columna centrada de las pantallas de entrada; se desplaza si no cabe. */
@Composable
internal fun GateColumn(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { content() }
    }
}

@Composable
internal fun GateTitle(text: String) = Text(text, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
