package com.swayway.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Renders **term** markers in [text] as bold runs. Lets domain-layer
 * strings (which can't depend on Compose) carry term emphasis without
 * pulling AnnotatedString into :common.
 */
internal fun boldedTermsAnnotatedString(text: String): AnnotatedString =
    buildAnnotatedString {
        var index = 0
        val bold = SpanStyle(fontWeight = FontWeight.Bold)
        while (index < text.length) {
            val open = text.indexOf("**", index)
            if (open < 0) {
                append(text.substring(index))
                return@buildAnnotatedString
            }
            val close = text.indexOf("**", open + 2)
            if (close < 0) {
                append(text.substring(index))
                return@buildAnnotatedString
            }
            append(text.substring(index, open))
            withStyle(bold) { append(text.substring(open + 2, close)) }
            index = close + 2
        }
    }
