package com.focusguard.ui.protection

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.focusguard.decision.RedirectAddress
import com.focusguard.ui.components.FgActionRow
import com.focusguard.ui.components.FgCell
import com.focusguard.ui.components.FgGroup
import com.focusguard.ui.profiles.GroupStack

/** La dirección a la que se envía el navegador al sacarlo de una web bloqueada (B3). */
@Composable
internal fun RedirectCard(address: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val saved = if (address == RedirectAddress.BLANK) "" else address
    var entry by rememberSaveable(address) { mutableStateOf(saved) }
    GroupStack(modifier) {
        FgGroup(
            footer = "Vacía es una página en blanco. No vale una web para adultos ni una de tu lista de bloqueo; si más adelante pasa a estarlo, " +
                "se abre la página en blanco. Se usa cuando FocusGuard tiene que escribir en la barra: si con «atrás» no basta, y en las páginas " +
                "de ajustes ocultos del navegador. Requiere Android 11 o superior.",
        ) {
            FgCell { OutlinedTextField(value = entry, onValueChange = { entry = it }, label = { Text("Dirección") }, singleLine = true, modifier = Modifier.fillMaxWidth()) }
            FgActionRow("Guardar", { onChange(entry) }, enabled = entry.trim() != saved)
        }
    }
}
