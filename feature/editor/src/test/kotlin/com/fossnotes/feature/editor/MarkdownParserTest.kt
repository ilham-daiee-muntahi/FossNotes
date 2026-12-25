package com.fossnotes.feature.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun `parses headings, paragraphs, lists, blockquotes, code blocks, rules, and tables`() {
        val md = """
            # Physiology Overview
            
            Homeostasis keeps **internal** state *stable*.
            
            > Tip: Remember `ATP` powers active transport.
            
            - Osmosis
            - Active transport
            
            1. Prophase
            2. Metaphase
            
            ```kotlin
            val rate = 42
            println(rate)
            ```
            
            | Organ | Function |
            | --- | --- |
            | Heart | Pumps blood |
            | Lungs | Gas exchange |
            
            ---
        """.trimIndent()

        val blocks = MarkdownParser.parseBlocks(md)
        assertEquals(8, blocks.size)
        assertEquals(MarkdownBlock.Heading(1, "Physiology Overview"), blocks[0])
        assertEquals(MarkdownBlock.Paragraph("Homeostasis keeps **internal** state *stable*."), blocks[1])
        assertEquals(MarkdownBlock.Blockquote(listOf("Tip: Remember `ATP` powers active transport.")), blocks[2])
        assertEquals(MarkdownBlock.BulletList(listOf("Osmosis", "Active transport")), blocks[3])
        assertEquals(MarkdownBlock.OrderedList(listOf(1 to "Prophase", 2 to "Metaphase")), blocks[4])
        assertEquals(MarkdownBlock.CodeBlock("kotlin", "val rate = 42\nprintln(rate)"), blocks[5])
        assertEquals(
            MarkdownBlock.Table(
                headers = listOf("Organ", "Function"),
                rows = listOf(listOf("Heart", "Pumps blood"), listOf("Lungs", "Gas exchange")),
            ),
            blocks[6],
        )
        assertEquals(MarkdownBlock.HorizontalRule, blocks[7])
    }

    @Test
    fun `parses inline bold, italic, bold italic, strikethrough, code, and links`() {
        val tokens = MarkdownParser.parseInline(
            "See **bold**, *italic*, ***both***, ~~old~~, `val x`, and [Docs](https://example.com)!",
        )
        assertTrue(tokens.contains(MarkdownInline.Bold("bold")))
        assertTrue(tokens.contains(MarkdownInline.Italic("italic")))
        assertTrue(tokens.contains(MarkdownInline.BoldItalic("both")))
        assertTrue(tokens.contains(MarkdownInline.Strikethrough("old")))
        assertTrue(tokens.contains(MarkdownInline.InlineCode("val x")))
        assertTrue(tokens.contains(MarkdownInline.Link("Docs", "https://example.com")))
    }

    @Test
    fun `preserves snake_case identifiers without falsely italicizing`() {
        val tokens = MarkdownParser.parseInline("Use page_margin_left_px directly.")
        assertEquals(listOf(MarkdownInline.Plain("Use page_margin_left_px directly.")), tokens)
    }
}
