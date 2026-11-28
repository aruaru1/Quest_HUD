package com.aruaru.questhud.ui

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext

/**
 * User-visible text produced outside Compose. Logic keeps resource ids (or raw text that came
 * from the user or a remote service) and the UI resolves them in the current app locale.
 * Arguments may themselves be [UiText]; they are resolved before formatting.
 */
sealed interface UiText {
    /** Text that must not be translated: user data, remote titles, platform error details. */
    data class Raw(val value: String) : UiText

    data class Res(@StringRes val id: Int, val args: List<Any> = emptyList()) : UiText

    data class Plural(@PluralsRes val id: Int, val quantity: Int, val args: List<Any> = emptyList()) : UiText

    data class Joined(val parts: List<UiText>, val separator: String = ", ") : UiText

    fun resolve(resources: Resources): String = when (this) {
        is Raw -> value
        is Res -> if (args.isEmpty()) {
            resources.getString(id)
        } else {
            resources.getString(id, *args.map { it.resolveArg(resources) }.toTypedArray())
        }
        is Plural -> resources.getQuantityString(id, quantity, *args.map { it.resolveArg(resources) }.toTypedArray())
        is Joined -> parts.joinToString(separator) { it.resolve(resources) }
    }

    companion object {
        fun of(@StringRes id: Int, vararg args: Any): UiText = Res(id, args.toList())
        fun raw(value: String): UiText = Raw(value)
    }
}

private fun Any.resolveArg(resources: Resources): Any = if (this is UiText) resolve(resources) else this

@Composable
@ReadOnlyComposable
fun UiText.asString(): String {
    // Reading the configuration keeps the text in sync with locale changes, like stringResource.
    LocalConfiguration.current
    return resolve(LocalContext.current.resources)
}
