package com.bespectacledcyborg.remoteexplorer.data.tags

import org.junit.Assert.assertEquals
import org.junit.Test

class TranslatedTagsTest {

    private fun groups(
        labels: Map<String, String>,
        grouped: Set<String> = emptySet(),
        hidden: Set<String> = emptySet(),
        known: List<String> = emptyList(),
    ) = translatedGroups(labels, grouped, hidden, known).associate { it.canonical to it.members }

    @Test
    fun `a translated tag is one entry naming both languages`() {
        assertEquals(
            mapOf("translated/騎乗位 · cowgirl position" to listOf("騎乗位")),
            groups(mapOf("騎乗位" to "cowgirl position"), known = listOf("騎乗位", "cowgirl")),
        )
    }

    @Test
    fun `a raw tag spelling the English joins the entry whatever its case or width`() {
        assertEquals(
            mapOf("translated/アスナ · asuna" to listOf("アスナ", "ASUNA", "ａｓｕｎａ")),
            groups(mapOf("アスナ" to "asuna"), known = listOf("アスナ", "ASUNA", "ａｓｕｎａ")),
        )
    }

    @Test
    fun `two translations of one raw English tag share its entry`() {
        assertEquals(
            mapOf("translated/僧侶 / 神官 · Priest" to listOf("僧侶", "神官", "priest")),
            groups(mapOf("僧侶" to "Priest", "神官" to "priest"), known = listOf("priest")),
        )
    }

    @Test
    fun `two tags that only share a translation stay apart`() {
        assertEquals(
            mapOf(
                "translated/モナ · Mona" to listOf("モナ"),
                "translated/莫娜 · Mona" to listOf("莫娜"),
            ),
            groups(mapOf("莫娜" to "Mona", "モナ" to "Mona")),
        )
    }

    @Test
    fun `grouped and hidden tags are left to their group or left out`() {
        assertEquals(
            mapOf("translated/束縛 · bondage" to listOf("束縛")),
            groups(
                mapOf("眼鏡" to "glasses", "女の子" to "girl", "束縛" to "bondage"),
                grouped = setOf("眼鏡", "bondage"),
                hidden = setOf("女の子"),
                known = listOf("bondage"),
            ),
        )
    }

    @Test
    fun `a blank translation makes no entry`() {
        assertEquals(emptyMap<String, List<String>>(), groups(mapOf("着衣" to " ")))
    }
}
