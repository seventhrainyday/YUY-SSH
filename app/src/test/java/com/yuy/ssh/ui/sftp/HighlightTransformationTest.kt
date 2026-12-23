package com.yuy.ssh.ui.sftp

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlightTransformationTest {

    private val colors = HighlightColors(
        keyword = Color(0xFF112233), string = Color(0xFF445566), comment = Color(0xFF778899),
        number = Color(0xFFAABBCC), key = Color(0xFFDDEEFF),
    )

    @Test
    fun yaml_spans_are_applied_with_expected_colors_and_identity_mapping() {
        val text = "name: demo\n# note\nport: 8080\nflag: true"
        val spans = CodeHighlight.spans(text, CodeLang.YAML)
        val out = HighlightTransformation(spans, colors).filter(AnnotatedString(text))
        // 文本不变
        assertEquals(text, out.text.text)
        // 键名用 key 颜色
        val keySpan = out.text.spanStyles.first { it.start == 0 }
        assertEquals("name", text.substring(keySpan.start, keySpan.end))
        assertEquals(colors.key, keySpan.item.color)
        // 注释用 comment 颜色（含斜体）
        val commentSpan = out.text.spanStyles.first { text.substring(it.start, it.end) == "# note" }
        assertEquals(colors.comment, commentSpan.item.color)
        assertTrue(commentSpan.item.fontStyle != null)
        // 数字用 number 颜色
        val numSpan = out.text.spanStyles.first { text.substring(it.start, it.end) == "8080" }
        assertEquals(colors.number, numSpan.item.color)
        // 布尔用 keyword 颜色
        val boolSpan = out.text.spanStyles.first { text.substring(it.start, it.end) == "true" }
        assertEquals(colors.keyword, boolSpan.item.color)
    }

    @Test
    fun json_key_and_string_get_different_colors() {
        val text = """{"host": "vps"}"""
        val spans = CodeHighlight.spans(text, CodeLang.JSON)
        val out = HighlightTransformation(spans, colors).filter(AnnotatedString(text))
        val key = out.text.spanStyles.first { text.substring(it.start, it.end) == "\"host\"" }
        val value = out.text.spanStyles.first { text.substring(it.start, it.end) == "\"vps\"" }
        assertEquals(colors.key, key.item.color)
        assertEquals(colors.string, value.item.color)
    }
}
