package com.crispvanelabs.diemleaf.core.designsystem

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

/**
 * Window-scoped registry tracking the live window bounds and focus state of all textboxes
 * within the current Activity, ModalBottomSheet, or Dialog window.
 */
@Stable
class DiemleafTextFieldBoundsRegistry {
    private val boundsByKey = mutableMapOf<Any, Rect>()
    private val focusedKeys = mutableSetOf<Any>()

    fun updateBounds(key: Any, boundsInWindow: Rect) {
        boundsByKey[key] = boundsInWindow
    }

    fun setFocused(key: Any, focused: Boolean) {
        if (focused) {
            focusedKeys.add(key)
        } else {
            focusedKeys.remove(key)
        }
    }

    fun remove(key: Any) {
        boundsByKey.remove(key)
        focusedKeys.remove(key)
    }

    fun hasActiveFocus(): Boolean = focusedKeys.isNotEmpty()

    fun containsWindowPoint(windowPoint: Offset): Boolean =
        boundsByKey.values.any { rect -> !rect.isEmpty && rect.contains(windowPoint) }
}

val LocalDiemleafTextFieldBoundsRegistry = staticCompositionLocalOf {
    DiemleafTextFieldBoundsRegistry()
}

/**
 * Provides an isolated [DiemleafTextFieldBoundsRegistry] for a separate Android window
 * (such as a [androidx.compose.material3.ModalBottomSheet], [androidx.compose.material3.AlertDialog],
 * or [androidx.compose.ui.window.Dialog]) so window coordinates never collide with the host Activity.
 */
@Composable
fun DiemleafKeyboardDismissScope(
    content: @Composable (DiemleafTextFieldBoundsRegistry) -> Unit,
) {
    val registry = remember { DiemleafTextFieldBoundsRegistry() }
    CompositionLocalProvider(LocalDiemleafTextFieldBoundsRegistry provides registry) {
        content(registry)
    }
}

/**
 * Root container that provides a fresh [DiemleafTextFieldBoundsRegistry] and automatically
 * clears focus and hides the software keyboard when the user taps or swipes outside any
 * registered textbox while a textbox is actively focused.
 */
@Composable
fun DiemleafKeyboardDismissContainer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    DiemleafKeyboardDismissScope { registry ->
        Box(
            modifier = modifier.dismissKeyboardOnOutsideInteraction(registry),
            content = content,
        )
    }
}

/**
 * Registers a textbox's live window bounds and focus state with the enclosing
 * [DiemleafTextFieldBoundsRegistry]. Attach to every TextField / OutlinedTextField.
 */
fun Modifier.registerDiemleafTextFieldBounds(): Modifier = composed {
    val registry = LocalDiemleafTextFieldBoundsRegistry.current
    val key = remember { Any() }
    DisposableEffect(registry, key) {
        onDispose { registry.remove(key) }
    }
    this
        .onFocusChanged { focusState ->
            registry.setFocused(key, focusState.hasFocus)
        }
        .onGloballyPositioned { coordinates ->
            if (coordinates.isAttached) {
                registry.updateBounds(key, coordinates.boundsInWindow())
            } else {
                registry.remove(key)
            }
        }
}

/**
 * Observes pointer gestures in [PointerEventPass.Initial] without consuming them:
 * - If a textbox is actively focused and a touch starts outside all registered textboxes,
 *   dragging/swiping past touchSlop hides the keyboard immediately without interrupting scroll,
 *   and completing a tap hides the keyboard on pointer-up without shifting button hit targets.
 * - Touches starting inside any registered textbox leave the keyboard visible.
 */
fun Modifier.dismissKeyboardOnOutsideInteraction(
    registry: DiemleafTextFieldBoundsRegistry,
): Modifier = composed {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var containerCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    this
        .onGloballyPositioned { containerCoordinates = it }
        .pointerInput(registry, focusManager, keyboardController) {
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Initial,
                )
                if (!registry.hasActiveFocus()) return@awaitEachGesture

                val coords = containerCoordinates
                if (coords == null || !coords.isAttached) return@awaitEachGesture

                val downWindowPos = coords.localToWindow(down.position)
                if (registry.containsWindowPoint(downWindowPos)) {
                    return@awaitEachGesture
                }

                val downPosition = down.position
                var dismissed = false
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                        ?: break

                    if (!dismissed) {
                        val distance = (change.position - downPosition).getDistance()
                        if (distance > touchSlop) {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                            dismissed = true
                        }
                    }

                    if (!change.pressed) {
                        if (!dismissed) {
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                        }
                        break
                    }
                }
            }
        }
}
