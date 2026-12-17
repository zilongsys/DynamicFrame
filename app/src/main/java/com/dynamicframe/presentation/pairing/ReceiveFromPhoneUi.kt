package com.dynamicframe.presentation.pairing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dynamicframe.domain.pairing.ReceiveTarget
import com.dynamicframe.presentation.device.LocalDeviceProfile
import com.dynamicframe.ui.theme.NostalgiaActionButton

/** Ajustes › Fotos › «Recibir fotos desde el móvil». */
@Composable
fun ReceiveFromPhoneSettingsItem() {
    val device = LocalDeviceProfile.current
    var open by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NostalgiaActionButton(
            text = "Recibir fotos desde el móvil",
            icon = Icons.Default.PhoneAndroid,
            onClick = { open = true },
        )
        Text(
            text = "El móvil, en la misma wifi, abre una dirección en el navegador y envía fotos o vídeos con un código.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
            modifier = Modifier.padding(start = if (device.isTv) 0.dp else 4.dp, end = 8.dp),
        )
    }

    if (open) ReceiveFromPhoneDialog(onClose = { open = false })
}

/** Mientras está abierto hay un servidor escuchando en la red de casa; al cerrarlo se apaga. */
@Composable
fun ReceiveFromPhoneDialog(
    onClose: () -> Unit,
    viewModel: ReceiveFromPhoneViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        viewModel.start()
        onDispose { viewModel.stop() }
    }

    AlertDialog(
        onDismissRequest = onClose,
        icon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
        title = { Text("Recibir fotos desde el móvil") },
        text = {
            when (val s = state) {
                ReceiveUiState.Idle, ReceiveUiState.Starting -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                    Text("Preparando la conexión…")
                }
                is ReceiveUiState.Error -> Text(s.message)
                is ReceiveUiState.Ready -> ReadyContent(s)
            }
        },
        confirmButton = {
            if (state is ReceiveUiState.Error) {
                NostalgiaActionButton(
                    text = "Reintentar",
                    modifier = Modifier.width(150.dp),
                    onClick = {
                        viewModel.stop()
                        viewModel.start()
                    },
                )
            } else {
                NostalgiaActionButton(text = "Terminar", modifier = Modifier.width(150.dp), onClick = onClose)
            }
        },
        dismissButton = if (state is ReceiveUiState.Error) {
            { NostalgiaActionButton(text = "Cerrar", modifier = Modifier.width(150.dp), onClick = onClose) }
        } else null,
    )
}

@Composable
private fun ReadyContent(s: ReceiveUiState.Ready) {
    val muted = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("1. Conecta el móvil a la misma wifi que este marco.", color = muted)
        Text("2. Abre el navegador del móvil y escribe:", color = muted)
        Highlight(s.url, fontSize = 22.sp)
        Text("3. Escribe este código:", color = muted)
        Highlight(s.code.chunked(3).joinToString(" "), fontSize = 34.sp, letterSpacing = 4.sp)

        val destination = when (s.target) {
            ReceiveTarget.GALLERY -> "Se guardan en la galería del dispositivo (DynamicFrame)."
            ReceiveTarget.APP_FOLDER -> "Se guardan en la carpeta «Desde el móvil», que se añade a tus carpetas."
        }
        Text(destination, fontSize = 13.sp, color = muted)
        if (s.switchesFromGallery) {
            Text(
                "Este Android no permite guardar en la galería: al llegar la primera foto, el marco " +
                    "mostrará tus carpetas en lugar de la galería. Puedes volver a la galería quitando la carpeta.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Text(
            text = when (s.receivedCount) {
                0 -> "Esperando fotos…"
                1 -> "Recibida 1: ${s.lastName.orEmpty()}"
                else -> "Recibidas ${s.receivedCount}. Última: ${s.lastName.orEmpty()}"
            },
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            "Mientras esta ventana esté abierta, el marco acepta envíos con este código. Al cerrarla se desconecta.",
            fontSize = 12.sp,
            color = muted,
        )
    }
}

@Composable
private fun Highlight(text: String, fontSize: androidx.compose.ui.unit.TextUnit, letterSpacing: androidx.compose.ui.unit.TextUnit = 0.sp) {
    Text(
        text = text,
        fontSize = fontSize,
        letterSpacing = letterSpacing,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
