package com.rustide.android.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RustLexerTest {
    private fun lex(src: String) = RustLexer.tokenize(src).map { src.substring(it.start, it.end) to it.kind }

    @Test
    fun keywordsTypesNumbersAndFunctions() {
        assertEquals(
            listOf(
                "fn" to TokenKind.Keyword, "main" to TokenKind.Function,
                "let" to TokenKind.Keyword, "i32" to TokenKind.Type, "5" to TokenKind.Number,
            ),
            lex("fn main() { let x: i32 = 5; }"),
        )
    }

    @Test
    fun lifetimeVersusCharLiteral() {
        assertEquals(
            listOf(
                "fn" to TokenKind.Keyword, "f" to TokenKind.Function, "'a" to TokenKind.Lifetime,
                "'a" to TokenKind.Lifetime, "str" to TokenKind.Type,
            ),
            lex("fn f<'a>(x: &'a str)"),
        )
        assertEquals(listOf("'x'" to TokenKind.Char), lex("'x'"))
        assertEquals(listOf("'\\n'" to TokenKind.Char), lex("'\\n'"))
        assertEquals(listOf("'\\''" to TokenKind.Char), lex("'\\''"))
        assertEquals(listOf("'static" to TokenKind.Lifetime), lex("'static"))
    }

    @Test
    fun stringsWithEscapesAndRawStrings() {
        assertEquals(listOf("\"a\\\"b\"" to TokenKind.Str), lex("\"a\\\"b\""))
        val raw = "r#\"he said \"hi\"\"#"
        assertEquals(listOf(raw to TokenKind.Str), lex(raw))
        assertEquals(listOf("b\"xy\"" to TokenKind.Str), lex("b\"xy\""))
        assertEquals(listOf("b'x'" to TokenKind.Char), lex("b'x'"))
    }

    @Test
    fun nestedBlockCommentsAndDocComments() {
        assertEquals(
            listOf("/* a /* b */ c */" to TokenKind.Comment, "let" to TokenKind.Keyword),
            lex("/* a /* b */ c */ let"),
        )
        assertEquals(listOf("/// doc" to TokenKind.DocComment), lex("/// doc"))
        assertEquals(listOf("//// bukan doc" to TokenKind.Comment), lex("//// bukan doc"))
        assertEquals(listOf("//! krat" to TokenKind.DocComment), lex("//! krat"))
    }

    @Test
    fun macrosAndNotEqual() {
        assertEquals(listOf("println!" to TokenKind.Macro, "\"x\"" to TokenKind.Str), lex("println!(\"x\")"))
        assertTrue(lex("a != b").none { it.second == TokenKind.Macro })
    }

    @Test
    fun numberForms() {
        assertEquals(
            listOf("0xFF_u8", "1_000", "3.14f32", "2e-3").map { it to TokenKind.Number },
            lex("0xFF_u8 1_000 3.14f32 2e-3"),
        )
        assertEquals(listOf("1" to TokenKind.Number, "2" to TokenKind.Number), lex("1..2"))
    }

    @Test
    fun attributesAndConstants() {
        assertEquals(listOf("#[derive(Debug)]" to TokenKind.Attribute), lex("#[derive(Debug)]"))
        assertEquals(listOf("#![allow(dead_code)]" to TokenKind.Attribute), lex("#![allow(dead_code)]"))
        assertEquals(listOf("MAX_SIZE" to TokenKind.Constant, "Vec" to TokenKind.Type), lex("MAX_SIZE Vec"))
    }

    @Test
    fun unterminatedInputDoesNotCrash() {
        lex("\"abc")
        lex("/* abc")
        lex("r##\"abc")
        lex("'")
        lex("#[abc")
    }
}
