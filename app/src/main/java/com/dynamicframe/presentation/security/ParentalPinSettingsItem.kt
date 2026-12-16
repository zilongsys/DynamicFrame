package com.dynamicframe.presentation.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Password
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dynamicframe.domain.security.PinCodec
import com.dynamicframe.presentation.device.LocalDeviceProfile
import com.dynamicframe.ui.theme.NostalgiaActionButton

/** Ajustes › Sistema › «PIN de salón»: crear, cambiar o quitar. Ajustes ya está desbloqueado aquí. */
@Composable
fun ParentalPinSettingsItem() {
    val lock = rememberParentalLock()
    val encoded by lock.pinEncoded.collectAsStateWithLifecycle()
    val pinSet = PinCodec.isSet(encoded.orEmpty())
    val device = LocalDeviceProfile.current
    var showSetup by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    if (showSetup) {
        PinSetupDialog(
            onPinCreated = { pin ->
                lock.setPin(pin)
                showSetup = false
            },
            onDismiss = { showSetup = false },
        )
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text("¿Quitar el PIN de salón?") },
            text = { Text("Cualquiera podrá abrir Ajustes y borrar fotos o vídeos sin PIN.") },
            confirmButton = {
                NostalgiaActionButton(
                    text = "Quitar PIN",
                    destructive = true,
                    modifier = Modifier.width(150.dp),
                    onClick = {
                        lock.removePin()
                        confirmRemove = false
                    },
                )
            },
            dismissButton = {
                NostalgiaActionButton(text = "Cancelar", modifier = Modifier.width(150.dp), onClick = { confirmRemove = false })
            },
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = if (device.isTv) 10.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(
                if (pinSet) Icons.Default.Password else Icons.Default.LockOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.size(if (device.isTv) 26.dp else 22.dp),
            )
            Column {
                Text("PIN de salón", fontSize = if (device.isTv) 16.sp else 14.sp)
                Text(
                    if (pinSet) "Activado" else "Sin PIN",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NostalgiaActionButton(
                text = if (pinSet) "Cambiar PIN" else "Crear PIN",
                modifier = Modifier.weight(1f),
                onClick = { showSetup = true },
            )
            if (pinSet) {
                NostalgiaActionButton(
                    text = "Quitar PIN",
                    destructive = true,
                    modifier = Modifier.weight(1f),
                    onClick = { confirmRemove = true },
                )
            }
        }
        Text(
            text = "Pide ${PinCodec.PIN_LENGTH} cifras para abrir Ajustes y para borrar fotos o vídeos. " +
                "Tras escribirlo queda abierto 10 minutos. Si lo olvidas: Ajustes de Android › Apps › " +
                "DynamicFrame › Borrar datos (se pierden también los demás ajustes).",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            modifier = Modifier.padding(start = 38.dp, end = 8.dp),
        )
    }
}
