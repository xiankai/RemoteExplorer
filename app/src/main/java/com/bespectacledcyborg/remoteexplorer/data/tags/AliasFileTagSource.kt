package com.bespectacledcyborg.remoteexplorer.data.tags

import LocalDatabaseDataSource
import android.util.Log
import com.bespectacledcyborg.remoteexplorer.data.db.TagAlias
import kotlinx.serialization.Serializable
import java.io.BufferedReader

class AliasFileTagSource(
    private val files: TagIndexFiles,
    private val localDatabaseDataSource: LocalDatabaseDataSource,
) : TagSource {

    /**
     * Replaces this connection's aliases if the share has a generation it has not seen.
     *
     * [limit] does not apply — the file is one unit, and tens of kilobytes. [reindexAll]
     * takes it again regardless of generation.
     */
    override suspend fun index(
        connectionId: Int,
        reindexAll: Boolean,
        limit: Int,
    ): TagIndexProgress {
        // Read before the body, and it is this generation that gets stored. The generator
        // writes the body first and the meta after, so a build landing between the two reads
        // leaves newer content under an older generation — which the next pass sees as a
        // change and re-pulls. The other order would store a generation against content
        // older than it, and nothing would notice until the build after.
        val meta = readMeta(connectionId) ?: return TagIndexProgress.NOTHING

        if (!reindexAll &&
            localDatabaseDataSource.getTagAliasGeneration(connectionId) == meta.generation
        ) {
            return TagIndexProgress.NOTHING
        }

        val stream = files.openWhole(connectionId, TagIndex.ALIASES)
        if (stream == null) {
            // A meta with no file is a build caught half way, or a file deleted by hand.
            // Either way there is nothing to replace the current aliases with, and emptying
            // them would make every alias-widened lookup narrow again for no reason.
            Log.w(TAG, "${TagIndex.ALIASES_META} is there but ${TagIndex.ALIASES} is not")
            return TagIndexProgress.NOTHING
        }

        var lines = 0
        val groups = stream.use { raw ->
            BufferedReader(raw.reader()).lineSequence()
                .filter { it.isNotBlank() }
                .onEach { lines++ }
                .mapNotNull(::parseTagAliasLine)
                .toList()
        }
        if (groups.isEmpty() && lines > 0) {
            // A file with lines and not one usable group is a format this build cannot read,
            // not a mapping that has been emptied. Replacing would drop every alias and burn
            // the generation, so nothing would retry until the next build. Keep what there
            // is, and leave the generation unrecorded so the next pass tries again. An empty
            // file is different: that is a real build with no groups, and it replaces.
            Log.w(TAG, "${TagIndex.ALIASES} has $lines lines and no usable group; keeping the old ones")
            return TagIndexProgress.NOTHING
        }
        val grouped = withCanonicalsAsMembers(groups)
        val translated = translatedGroups(
            labels = meta.labels,
            grouped = grouped.flatMapTo(mutableSetOf()) { it.members },
            hidden = meta.hidden.toSet(),
            known = localDatabaseDataSource.getKnownTags(),
        )
        val aliases = (grouped + translated).flatMap { group ->
            group.members.map { TagAlias(connectionId, tag = it, canonical = group.canonical) }
        }

        localDatabaseDataSource.replaceTagAliases(
            connectionId, aliases, meta.generation, meta.hidden,
        )
        Log.i(TAG, "Aliases generation ${meta.generation}: ${groups.size} groups, ${translated.size} translated for $connectionId")
        return TagIndexProgress(groups.size, mayHaveMore = false)
    }

    private suspend fun readMeta(connectionId: Int): TagAliasMeta? {
        val bytes = files.readWhole(connectionId, TagIndex.ALIASES_META) ?: return null
        return runCatching {
            TagIndex.json.decodeFromString<TagAliasMeta>(bytes.decodeToString())
        }.getOrElse {
            // Same rule as the index's meta: unreadable is the same as absent.
            Log.w(TAG, "Could not read ${TagIndex.ALIASES_META}", it)
            null
        }
    }

    private companion object {
        const val TAG = "AliasFileTagSource"
    }
}

@Serializable
data class TagAliasMeta(
    val schema: Int,
    @Serializable(with = GenerationSerializer::class) val generation: String,
    val hidden: List<String> = emptyList(),
    val labels: Map<String, String> = emptyMap(),
)

/** One line of `aliases.ndjson`: raw tags that name the same thing, under an opaque key. */
@Serializable
data class TagAliasGroup(
    val canonical: String,
    val members: List<String>,
)

internal fun withCanonicalsAsMembers(groups: List<TagAliasGroup>): List<TagAliasGroup> {
    val membersOfSomeGroup = groups.flatMapTo(mutableSetOf()) { it.members }
    return groups.map { group ->
        if (group.canonical in membersOfSomeGroup) group
        else group.copy(members = group.members + group.canonical)
    }
}

/**
 * Parses one line, or returns null for one this build cannot use.
 *
 * Same rule as the index: a bad line costs that group, never the file. A group with fewer
 * than two members is dropped as well — it aliases nothing, and storing it would only add a
 * row to every lookup.
 */
fun parseTagAliasLine(line: String): TagAliasGroup? {
    val trimmed = line.trim()
    if (trimmed.isEmpty()) return null
    val group = runCatching { TagIndex.json.decodeFromString<TagAliasGroup>(trimmed) }.getOrNull()
        ?: return null
    if (group.canonical.isEmpty()) return null
    val members = group.members.filter { it.isNotEmpty() }.distinct()
    if (members.size < 2) return null
    return group.copy(members = members)
}
