package com.swayway.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Renders markdown-style emphasis markers in [text]:
 *   ***term*** → bold + italic
 *   **term**   → bold
 * Lets domain-layer strings (which can't depend on Compose) carry term
 * emphasis without pulling AnnotatedString into :common. The longer marker
 * is checked first so a `***` opener is never misread as `**` + `*`.
 */
internal fun boldedTermsAnnotatedString(text: String): AnnotatedString =
    buildAnnotatedString {
        var index = 0
        while (index < text.length) {
            val (marker, style) =
                nextMarker(text, index) ?: run {
                    append(text.substring(index))
                    return@buildAnnotatedString
                }
            val open = text.indexOf(marker, index)
            val close = text.indexOf(marker, open + marker.length)
            if (close < 0) {
                append(text.substring(index))
                return@buildAnnotatedString
            }
            append(text.substring(index, open))
            withStyle(style) { append(text.substring(open + marker.length, close)) }
            index = close + marker.length
        }
    }

private fun nextMarker(
    text: String,
    from: Int,
): Pair<String, SpanStyle>? {
    val tripleOpen = text.indexOf("***", from).takeIf { it >= 0 }
    val doubleOpen = text.indexOf("**", from).takeIf { it >= 0 }
    val bold = SpanStyle(fontWeight = FontWeight.Bold)
    val boldItalic = SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)
    return when {
        tripleOpen != null && tripleOpen == doubleOpen -> "***" to boldItalic
        doubleOpen != null -> "**" to bold
        else -> null
    }
}
