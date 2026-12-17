package com.bespectacledcyborg.remoteexplorer.data.tags

import java.text.Normalizer
import java.util.Locale

const val TRANSLATED_ROOT = "translated/"

internal fun translatedGroups(
    labels: Map<String, String>,
    grouped: Set<String>,
    hidden: Set<String>,
    known: List<String>,
): List<TagAliasGroup> {
    val taken = grouped + hidden
    val knownBySpelling = known
        .filter { it !in taken && it !in labels }
        .groupBy(::spelling)
    return labels.entries
        .filter { (tag, english) -> tag !in taken && english.isNotBlank() }
        .groupBy { (_, english) -> spelling(english) }
        .flatMap { (spelling, translated) ->
            val spelledInEnglish = knownBySpelling[spelling].orEmpty()
            val english = translated.first().value.trim()
            val originals = translated.map { it.key }.sorted()
            if (spelledInEnglish.isEmpty()) {
                originals.map { translatedGroup(listOf(it), english, emptyList()) }
            } else {
                listOf(translatedGroup(originals, english, spelledInEnglish))
            }
        }
}

private fun translatedGroup(
    originals: List<String>,
    english: String,
    spelledInEnglish: List<String>,
) = TagAliasGroup(
    canonical = "$TRANSLATED_ROOT${originals.joinToString(" / ")} · $english",
    members = originals + spelledInEnglish,
)

private fun spelling(tag: String): String =
    Normalizer.normalize(tag, Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)
