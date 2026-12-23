package com.yuy.ssh.ui.sftp

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** 6D.2: 高亮配色（来自 MaterialTheme，由调用方传入）。 */
data class HighlightColors(
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val key: Color,
)

/** 把 [CodeHighlight.spans] 的区间套到文本上；不改长度，OffsetMapping 恒等。 */
class HighlightTransformation(
    private val spans: List<TokenSpan>,
    private val colors: HighlightColors,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val out = buildAnnotatedString {
            append(text)
            for (s in spans) {
                if (s.start < 0 || s.end > text.length || s.start >= s.end) continue
                val style = when (s.kind) {
                    TokenKind.KEYWORD -> SpanStyle(color = colors.keyword, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    TokenKind.KEY -> SpanStyle(color = colors.key, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    TokenKind.STRING -> SpanStyle(color = colors.string)
                    TokenKind.COMMENT -> SpanStyle(color = colors.comment, fontStyle = FontStyle.Italic)
                    TokenKind.NUMBER -> SpanStyle(color = colors.number)
                }
                addStyle(style, s.start, s.end)
            }
        }
        return TransformedText(out, OffsetMapping.Identity)
    }
}
