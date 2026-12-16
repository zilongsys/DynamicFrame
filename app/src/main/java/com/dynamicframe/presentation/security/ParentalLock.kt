package com.dynamicframe.presentation.security

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dynamicframe.domain.security.ParentalLockSession
import com.dynamicframe.domain.security.PinCheckResult
import com.dynamicframe.domain.security.PinCodec
import com.dynamicframe.domain.usecase.ObserveSlideshowConfigUseCase
import com.dynamicframe.domain.usecase.UpdateSlideshowConfigUseCase
import com.dynamicframe.presentation.device.LocalDeviceProfile
import com.dynamicframe.ui.theme.MemoriaPurple
import com.dynamicframe.ui.theme.requestFocusWhenReady
import com.dynamicframe.ui.theme.safeClickable
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ParentalLockViewModel @Inject constructor(
    observeConfig: ObserveSlideshowConfigUseCase,
    private val updateConfig: UpdateSlideshowConfigUseCase,
    private val session: ParentalLockSession,
) : ViewModel() {

    /** PIN codificado; `null` mientras se leen los ajustes. */
    val pinEncoded: StateFlow<String?> = observeConfig()
        .map { it.parentalPin }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun isPinSet(): Boolean = PinCodec.isSet(pinEncoded.value.orEmpty())

    fun isUnlocked(): Boolean {
        val encoded = pinEncoded.value ?: return false
        return session.isUnlocked(encoded, System.currentTimeMillis())
    }

    fun check(pin: String): PinCheckResult =
        session.check(pin, pinEncoded.value.orEmpty(), System.currentTimeMillis())

    fun setPin(pin: String) {
        val encoded = PinCodec.encode(pin)
        session.unlockAfterChange(System.currentTimeMillis())
        viewModelScope.launch { updateConfig { it.copy(parentalPin = encoded) } }
    }

    fun removePin() {
        viewModelScope.launch { updateConfig { it.copy(parentalPin = "") } }
    }

    fun lock() = session.lock()
}

/** Un único estado de bloqueo por actividad (Home, reproducción y Ajustes lo comparten). */
@Composable
fun rememberParentalLock(): ParentalLockViewModel {
    val activity = LocalContext.current as ComponentActivity
    return hiltViewModel(activity)
}

/**
 * Muestra [content] solo si no hay PIN o ya se escribió. Si no, pide el PIN en su lugar;
 * «Cancelar» llama a [onCancel]. Al salir de la pantalla protegida se vuelve a bloquear.
 */
@Composable
fun ParentalGate(
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val lock = rememberParentalLock()
    val encoded by lock.pinEncoded.collectAsStateWithLifecycle()
    var unlocked by remember { mutableStateOf(lock.isUnlocked()) }
    LaunchedEffect(encoded) { if (encoded != null) unlocked = lock.isUnlocked() }
    DisposableEffect(Unit) { onDispose { lock.lock() } }

    when {
        encoded == null -> Box(modifier.fillMaxSize())
        unlocked -> content()
        else -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            PinPadCard(
                title = "Ajustes protegidos",
                subtitle = "Escribe el PIN de salón para continuar.",
                onSubmit = { pin -> lock.check(pin).also { if (it == PinCheckResult.Ok) unlocked = true } },
                onCancel = onCancel,
            )
        }
    }
}

/** Ejecuta acciones protegidas (p. ej. borrar) pidiendo el PIN si hace falta. */
@Stable
class PinGuard internal constructor(private val lock: ParentalLockViewModel) {
    internal var pendingAction by mutableStateOf<(() -> Unit)?>(null)

    fun runProtected(action: () -> Unit) {
        if (lock.isUnlocked()) action() else pendingAction = action
    }
}

@Composable
fun rememberPinGuard(title: String = "Confirma con el PIN"): PinGuard {
    val lock = rememberParentalLock()
    val guard = remember(lock) { PinGuard(lock) }
    val encoded by lock.pinEncoded.collectAsStateWithLifecycle()
    val action = guard.pendingAction
    if (action != null) {
        // Si los ajustes terminan de cargar y no hay PIN, se ejecuta directamente.
        LaunchedEffect(encoded) {
            if (encoded != null && !lock.isPinSet()) {
                guard.pendingAction = null
                action()
            }
        }
        PinPadDialog(
            title = title,
            subtitle = "Esta acción está protegida con el PIN de salón.",
            onSubmit = { pin ->
                lock.check(pin).also {
                    if (it == PinCheckResult.Ok) {
                        guard.pendingAction = null
                        action()
                    }
                }
            },
            onDismiss = { guard.pendingAction = null },
        )
    }
    return guard
}

@Composable
fun PinPadDialog(
    title: String,
    subtitle: String,
    onSubmit: (String) -> PinCheckResult,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        PinPadCard(title = title, subtitle = subtitle, onSubmit = onSubmit, onCancel = onDismiss)
    }
}

/**
 * Crear o cambiar el PIN: se escribe dos veces. Devuelve el PIN por [onPinCreated].
 */
@Composable
fun PinSetupDialog(
    onPinCreated: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var firstEntry by remember { mutableStateOf<String?>(null) }
    var mismatch by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        val first = firstEntry
        PinPadCard(
            // La clave fuerza un teclado vacío al pasar al segundo paso.
            key = if (first == null) "first" else "repeat",
            title = if (first == null) "Nuevo PIN de salón" else "Repite el PIN",
            subtitle = when {
                mismatch -> "Los PIN no coinciden. Escríbelo de nuevo."
                first == null -> "Elige ${PinCodec.PIN_LENGTH} cifras. Se pedirán para abrir Ajustes y para borrar."
                else -> "Escríbelo otra vez para confirmarlo."
            },
            onSubmit = { pin ->
                if (first == null) {
                    mismatch = false
                    firstEntry = pin
                    PinCheckResult.Ok
                } else if (pin == first) {
                    onPinCreated(pin)
                    PinCheckResult.Ok
                } else {
                    mismatch = true
                    firstEntry = null
                    PinCheckResult.Wrong(0L)
                }
            },
            onCancel = onDismiss,
        )
    }
}

private val KeypadRows = listOf(
    listOf("1", "2", "3"),
    listOf("4", "5", "6"),
    listOf("7", "8", "9"),
    listOf("⌫", "0", "✕"),
)

@Composable
private fun PinPadCard(
    title: String,
    subtitle: String,
    onSubmit: (String) -> PinCheckResult,
    onCancel: () -> Unit,
    key: String = "",
) {
    val isTv = LocalDeviceProfile.current.isTv
    var entered by remember(key) { mutableStateOf("") }
    var error by remember(key) { mutableStateOf<String?>(null) }
    val firstKey = remember { FocusRequester() }

    LaunchedEffect(key) { if (isTv) firstKey.requestFocusWhenReady() }

    fun press(symbol: String) {
        when (symbol) {
            "⌫" -> entered = entered.dropLast(1)
            "✕" -> onCancel()
            else -> if (entered.length < PinCodec.PIN_LENGTH) {
                entered += symbol
                if (entered.length == PinCodec.PIN_LENGTH) {
                    val pin = entered
                    entered = ""
                    error = when (val result = onSubmit(pin)) {
                        PinCheckResult.Ok -> null
                        is PinCheckResult.Wrong -> if (result.lockedForMillis > 0L) {
                            "PIN incorrecto. Espera ${seconds(result.lockedForMillis)} s."
                        } else "PIN incorrecto."
                        is PinCheckResult.Locked -> "Demasiados intentos. Espera ${seconds(result.lockedForMillis)} s."
                    }
                }
            }
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        modifier = Modifier.onPreviewKeyEvent { event ->
            // Mandos con teclado numérico: escribir directamente.
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val digit = digitFor(event.key)
            when {
                digit != null -> { press(digit); true }
                event.key == Key.Backspace || event.key == Key.Delete -> { press("⌫"); true }
                else -> false
            }
        },
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 28.dp, vertical = 24.dp)
                .focusGroup(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Default.Lock, contentDescription = null, tint = MemoriaPurple, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, fontSize = if (isTv) 22.sp else 19.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                subtitle,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(280.dp),
            )
            Spacer(Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.semantics {
                    contentDescription = "${entered.length} de ${PinCodec.PIN_LENGTH} cifras"
                },
            ) {
                repeat(PinCodec.PIN_LENGTH) { i ->
                    Box(
                        Modifier
                            .size(16.dp)
                            .background(if (i < entered.length) MemoriaPurple else Color.Transparent, CircleShape)
                            .border(2.dp, MemoriaPurple, CircleShape),
                    )
                }
            }
            Text(
                text = error ?: " ",
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
            )
            KeypadRows.forEachIndexed { rowIndex, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEachIndexed { colIndex, symbol ->
                        PinKey(
                            symbol = symbol,
                            onClick = { press(symbol) },
                            modifier = if (rowIndex == 0 && colIndex == 0) Modifier.focusRequester(firstKey) else Modifier,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun PinKey(symbol: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val isTv = LocalDeviceProfile.current.isTv
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val size = if (isTv) 60.dp else 56.dp
    val icon: ImageVector? = when (symbol) {
        "⌫" -> Icons.AutoMirrored.Filled.Backspace
        "✕" -> Icons.Default.Close
        else -> null
    }
    val label = when (symbol) {
        "⌫" -> "Borrar cifra"
        "✕" -> "Cancelar"
        else -> symbol
    }
    val fg = if (focused) Color.White else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .size(size)
            .background(
                if (focused) MemoriaPurple else MaterialTheme.colorScheme.surfaceVariant,
                CircleShape,
            )
            .safeClickable(
                onClick = onClick,
                showFocusBorder = false,
                focusShape = CircleShape,
                interactionSource = source,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(24.dp))
        } else {
            Text(symbol, color = fg, fontSize = 22.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private fun seconds(millis: Long): Long = (millis + 999L) / 1000L

private fun digitFor(key: Key): String? = when (key) {
    Key.Zero, Key.NumPad0 -> "0"
    Key.One, Key.NumPad1 -> "1"
    Key.Two, Key.NumPad2 -> "2"
    Key.Three, Key.NumPad3 -> "3"
    Key.Four, Key.NumPad4 -> "4"
    Key.Five, Key.NumPad5 -> "5"
    Key.Six, Key.NumPad6 -> "6"
    Key.Seven, Key.NumPad7 -> "7"
    Key.Eight, Key.NumPad8 -> "8"
    Key.Nine, Key.NumPad9 -> "9"
    else -> null
}
