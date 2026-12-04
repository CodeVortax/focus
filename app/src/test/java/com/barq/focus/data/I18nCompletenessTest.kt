/*
 * Focus: focus, notes and study tools for Android
 * Copyright (C) 2026 MR.English2008
 *
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.barq.focus.data

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class I18nCompletenessTest {
    private val fmtRegex = Regex("%(?:\\d+\\$)?[sd%]")

    @Test
    fun allKeysContainsAllBuiltInArabicAndFormatPlaceholdersMatch() {
        val arAll = HashMap<String, String>(AR.size + AR_EXTRA.size + AR_V30.size).apply {
            putAll(AR)
            putAll(AR_EXTRA)
            putAll(AR_V30)
        }
        val keySet = ALL_KEYS.toSet()
        assertEquals(ALL_KEYS.size, keySet.size)
        val missingFromAllKeys = arAll.keys.filter { it !in keySet }
        assertTrue("Missing from ALL_KEYS: $missingFromAllKeys", missingFromAllKeys.isEmpty())

        arAll.forEach { (k, v) ->
            assertEquals("Format mismatch in Arabic for '$k'", fmtRegex.findAll(k).map { it.value }.toList(), fmtRegex.findAll(v).map { it.value }.toList())
        }
    }

    @Test
    fun builtInEuropeanLanguageAssetsContainEveryAllKey() {
        val keySet = ALL_KEYS.toSet()
        val langDir = listOf(
            File("src/main/assets/lang"),
            File("app/src/main/assets/lang")
        ).firstOrNull { it.isDirectory }
        assertTrue("Could not find assets/lang directory", langDir != null)

        for (code in listOf("ru", "de", "fr")) {
            val file = File(langDir!!, "$code.json")
            assertTrue("Missing asset ${file.path}", file.isFile)
            val root = JSONObject(file.readText(Charsets.UTF_8))
            assertEquals("lang", root.optString("focus"))
            assertEquals(code, root.optString("code"))
            val strings = root.getJSONObject("strings")
            val assetKeys = strings.keys().asSequence().toSet()
            val missing = keySet.filter { it !in assetKeys }
            assertTrue("$code.json missing ${missing.size} keys: ${missing.take(10)}", missing.isEmpty())

            assetKeys.forEach { k ->
                val v = strings.getString(k)
                assertEquals(
                    "Format mismatch in $code.json for '$k'",
                    fmtRegex.findAll(k).map { it.value }.sorted().toList(),
                    fmtRegex.findAll(v).map { it.value }.sorted().toList()
                )
            }
        }
    }
}
