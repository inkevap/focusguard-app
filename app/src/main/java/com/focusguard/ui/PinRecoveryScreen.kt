package com.focusguard.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.focusguard.decision.UnlockPattern
import com.focusguard.ui.components.PatternPad
import com.focusguard.ui.components.PinField
import com.focusguard.ui.components.PrimaryButton
import com.focusguard.ui.components.SecondaryButton

private const val CODE_DIGITS = 6

/** H9: pedir el código al correo, comprobarlo y, si nada depende del PIN actual, poner uno nuevo. */
@Composable
fun PinRecoveryScreen(viewModel: PinRecoveryViewModel, onUnlock: () -> Unit, onBack: () -> Unit) {
    GateColumn {
        GateTitle("Recuperar la entrada")
        val unavailable = viewModel.unavailableReason
        when {
            viewModel.verified && viewModel.canReset -> NewCredential(viewModel, onUnlock)
            viewModel.verified -> {
                GateText(
                    "Código correcto. Puedes entrar esta vez, pero tu PIN o patrón no cambia: hay un modo estricto o un candado de perfil " +
                        "que dependen de la protección actual.",
                )
                PrimaryButton("Entrar", onUnlock, Modifier.fillMaxWidth())
            }
            unavailable != null -> GateText(unavailable)
            else -> CodeForm(viewModel)
        }
        viewModel.message?.let { GateText(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        TextButton(onClick = onBack) { Text("Volver") }
    }
}

@Composable
private fun CodeForm(viewModel: PinRecoveryViewModel) {
    // Sobrevive a salir a leer el correo.
    var code by rememberSaveable { mutableStateOf("") }
    GateText("Te mandamos un código de 6 dígitos al correo de tu cuenta. Sirve para entrar en la app; no quita el modo estricto ni los candados.")
    SecondaryButton("Mandar el código", { viewModel.requestCode() }, enabled = !viewModel.busy)
    OutlinedTextField(
        value = code,
        onValueChange = { text -> code = text.filter(Char::isDigit).take(CODE_DIGITS) },
        label = { Text("Código") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
    PrimaryButton("Comprobar", { viewModel.verify(code) }, Modifier.fillMaxWidth(), enabled = code.length == CODE_DIGITS && !viewModel.busy)
}

@Composable
private fun NewCredential(viewModel: PinRecoveryViewModel, onUnlock: () -> Unit) {
    var usePattern by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var dots by remember { mutableStateOf(emptyList<Int>()) }
    GateText("Código correcto. Pon un PIN o patrón nuevo.")
    if (usePattern) PatternPad("Nuevo patrón (al menos 4 puntos)", dots, { dots = it })
    else PinField("Nuevo PIN de 4 a 8 dígitos", pin, { pin = it })
    TextButton(onClick = { usePattern = !usePattern }) { Text(if (usePattern) "Usar un PIN" else "Usar un patrón") }
    PrimaryButton(
        "Guardar y entrar",
        { if (if (usePattern) viewModel.newPattern(dots) else viewModel.newPin(pin)) onUnlock() },
        Modifier.fillMaxWidth(),
        enabled = if (usePattern) dots.size >= UnlockPattern.MIN_DOTS else pin.length >= 4,
    )
    TextButton(onClick = onUnlock) { Text("Entrar sin cambiarlo") }
}

@Composable
private fun GateText(text: String, modifier: Modifier = Modifier) = Text(text, modifier, textAlign = TextAlign.Center)
