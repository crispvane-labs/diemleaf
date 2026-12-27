package com.crispvanelabs.diemleaf.core.model.search

import com.crispvanelabs.diemleaf.core.model.ItemKind
import com.crispvanelabs.diemleaf.core.model.ItemStatus
import com.crispvanelabs.diemleaf.core.model.Priority
import com.crispvanelabs.diemleaf.core.model.ScheduleItem
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Sorting options across Calendar, Reminders, Integrated, Today, Pinned, and Unscheduled views:
 * - Date/Time: Date/Time Ascending / Date/Time Descending (top two options)
 * - Recency & Chronological: Oldest to Newest / Newest to Oldest
 * - Alphabetical: A to Z (Smallest to Largest) / Z to A (Largest to Smallest)
 */
enum class DiemleafSortOption(
    val shortLabel: String,
    val menuLabel: String,
) {
    DATE_TIME_ASCENDING(
        shortLabel = "Date/Time ↑",
        menuLabel = "Date/Time Ascending",
    ),
    DATE_TIME_DESCENDING(
        shortLabel = "Date/Time ↓",
        menuLabel = "Date/Time Descending",
    ),
    OLDEST_TO_NEWEST(
        shortLabel = "Oldest -> Newest",
        menuLabel = "Oldest to Newest (Smallest to Largest Date)",
    ),
    NEWEST_TO_OLDEST(
        shortLabel = "Newest -> Oldest",
        menuLabel = "Newest to Oldest (Largest to Smallest Date)",
    ),
    A_TO_Z(
        shortLabel = "A -> Z",
        menuLabel = "A to Z (Alphabetical / Smallest to Largest)",
    ),
    Z_TO_A(
        shortLabel = "Z -> A",
        menuLabel = "Z to A (Reverse Alphabetical / Largest to Smallest)",
    );

    fun <T> sortList(
        items: List<T>,
        titleSelector: (T) -> String,
        epochMillisSelector: (T) -> Long,
    ): List<T> {
        val titleKey = { item: T -> titleSelector(item).trim().lowercase(Locale.ROOT) }
        val epochKey = { item: T -> epochMillisSelector(item) }
        val undatedLast = compareBy<T> { epochKey(it) >= UNDATED_SORT_EPOCH_MS }
        return when (this) {
            DATE_TIME_ASCENDING, OLDEST_TO_NEWEST -> items.sortedWith(
                undatedLast
                    .thenBy(epochKey)
                    .thenBy(titleKey),
            )
            DATE_TIME_DESCENDING, NEWEST_TO_OLDEST -> items.sortedWith(
                undatedLast
                    .thenByDescending(epochKey)
                    .thenBy(titleKey),
            )
            A_TO_Z -> items.sortedWith(
                compareBy<T> { titleKey(it) }
                    .thenBy(epochKey),
            )
            Z_TO_A -> items.sortedWith(
                compareByDescending<T> { titleKey(it) }
                    .thenByDescending(epochKey),
            )
        }
    }

    companion object {
        /** Sentinel used by list ViewModels for items with no scheduled instant (year 2100+). */
        const val UNDATED_SORT_EPOCH_MS: Long = 4_102_444_800_000L
    }
}

/**
 * Normalized in-memory searchable document evaluated strictly in volatile RAM
 * (never logged or persisted to disk).
 */
data class DiemleafSearchDocument(
    val id: String,
    val title: String,
    val body: String = "",
    val relativePath: String = "",
    val tags: Set<String> = emptySet(),
    val dateIso: String = "", // YYYY-MM-DD when available
    val isPinned: Boolean = false,
    val isCloudPrivate: Boolean = true,
    val kind: ItemKind? = null,
    val isUnscheduled: Boolean = false,
    val isCompleted: Boolean = false,
    val isRepeating: Boolean = false,
    val priority: Priority = Priority.NONE,
) {
    companion object {
        fun fromScheduleItem(
            item: ScheduleItem,
            displayZone: ZoneId = item.zoneId,
            isLocalOnlyVault: Boolean = true,
            overrideDate: LocalDate? = null,
            overrideIsCompleted: Boolean? = null,
        ): DiemleafSearchDocument {
            val folder = when (item.kind) {
                ItemKind.EVENT, ItemKind.TIME_BLOCK -> "Calendar_Diemleaf"
                ItemKind.REMINDER -> "Reminders_Diemleaf"
            }
            val slug = slugify(item.title)
            val relativePath = "$folder/${slug}_${item.id.take(8)}.md"
            val resolvedDate = overrideDate ?: item.startInstant?.atZone(displayZone)?.toLocalDate()
            val extractedTags = (
                item.tags.map { normalizeTag(it) } +
                    extractPlainTags(item.title) +
                    extractPlainTags(item.notes)
                ).filter { it.isNotEmpty() }.toSet()

            val bodyCombined = buildString {
                if (item.notes.isNotBlank()) appendLine(item.notes)
                if (item.locationText.isNotBlank()) appendLine(item.locationText)
                item.subtasks.forEach { appendLine(it.title) }
            }

            val isRecurring = !item.rrule.isNullOrBlank()
            val resolvedCompleted = overrideIsCompleted
                ?: (!isRecurring && item.status == ItemStatus.COMPLETED)

            return DiemleafSearchDocument(
                id = item.id,
                title = item.title,
                body = bodyCombined,
                relativePath = relativePath,
                tags = extractedTags,
                dateIso = resolvedDate?.toString().orEmpty(),
                isPinned = item.isFlagged,
                isCloudPrivate = isLocalOnlyVault,
                kind = item.kind,
                isUnscheduled = false,
                isCompleted = resolvedCompleted,
                isRepeating = isRecurring,
                priority = item.priority,
            )
        }

        fun fromUnscheduledNote(
            id: String,
            text: String,
            createdAtEpochMs: Long,
            displayZone: ZoneId = ZoneId.systemDefault(),
            isLocalOnlyVault: Boolean = true,
        ): DiemleafSearchDocument {
            val firstLine = text.lineSequence().firstOrNull().orEmpty().ifBlank { text }
            val slug = slugify(firstLine)
            val dateStr = Instant.ofEpochMilli(createdAtEpochMs).atZone(displayZone).toLocalDate().toString()
            return DiemleafSearchDocument(
                id = id,
                title = firstLine,
                body = text,
                relativePath = "Unscheduled_Diemleaf/${slug}_${id.take(8)}.md",
                tags = extractPlainTags(text),
                dateIso = dateStr,
                isPinned = false,
                isCloudPrivate = isLocalOnlyVault,
                kind = null,
                isUnscheduled = true,
                isCompleted = false,
                isRepeating = false,
                priority = Priority.NONE,
            )
        }

        internal fun normalizeTag(raw: String): String =
            Normalizer.normalize(
                raw.trim().trimStart('#').trim('/').lowercase(Locale.ROOT),
                Normalizer.Form.NFC,
            )

        internal fun slugify(raw: String): String {
            val lower = Normalizer.normalize(raw, Normalizer.Form.NFC).lowercase(Locale.ROOT)
            val sb = StringBuilder()
            var lastHyphen = true
            for (ch in lower) {
                if (ch.isLetterOrDigit()) {
                    sb.append(ch)
                    lastHyphen = false
                    if (sb.length >= 48) break
                } else if (!lastHyphen) {
                    sb.append('-')
                    lastHyphen = true
                }
            }
            return sb.toString().trim('-').ifEmpty { "item" }
        }

        fun extractPlainTags(text: String): Set<String> {
            if (text.isEmpty()) return emptySet()
            val out = mutableSetOf<String>()
            var i = 0
            while (i < text.length) {
                if (text[i] == '#') {
                    val boundaryBefore = (i == 0) || text[i - 1].isWhitespace()
                    if (boundaryBefore && i + 1 < text.length && (text[i + 1] == '_' || text[i + 1].isLetter())) {
                        val token = StringBuilder()
                        var j = i + 1
                        var invalidTrailing = false
                        while (j < text.length) {
                            val c = text[j]
                            if (c.isLetterOrDigit() || c == '_' || c == '-' || c == '/') {
                                token.append(c)
                                j++
                            } else if (c.isWhitespace() || c in charArrayOf(',', '.', ';', ':', ')', ']', '!', '?')) {
                                break
                            } else {
                                invalidTrailing = true
                                break
                            }
                        }
                        val clean = normalizeTag(token.toString())
                        if (!invalidTrailing && clean.isNotEmpty() && clean.length <= 64) {
                            out.add(clean)
                        }
                        i = j
                        continue
                    }
                }
                i++
            }
            return out
        }
    }
}

sealed interface SearchExpr {
    data object MatchAll : SearchExpr
    data object MatchNone : SearchExpr
    data class And(val left: SearchExpr, val right: SearchExpr) : SearchExpr
    data class Or(val left: SearchExpr, val right: SearchExpr) : SearchExpr
    data class Not(val inner: SearchExpr) : SearchExpr

    data class Term(val value: String) : SearchExpr
    data class Phrase(val phrase: String) : SearchExpr
    data class Prefix(val stem: String) : SearchExpr
    data class Around(val left: String, val right: String, val distance: Int) : SearchExpr

    data object HasTag : SearchExpr
    data class Tag(val pattern: String, val isPrefix: Boolean) : SearchExpr
    data class InTitle(val value: String, val isPrefix: Boolean) : SearchExpr
    data class Filename(val value: String, val isPrefix: Boolean) : SearchExpr
    data class FileExtension(val ext: String) : SearchExpr
    data class AfterDate(val isoDate: String) : SearchExpr
    data class BeforeDate(val isoDate: String) : SearchExpr

    data object IsPinned : SearchExpr
    data object IsCloudPrivate : SearchExpr
    data object IsEvent : SearchExpr
    data object IsReminder : SearchExpr
    data object IsUnscheduled : SearchExpr
    data object IsCompleted : SearchExpr
    data object IsOpen : SearchExpr
    data object IsRepeating : SearchExpr
    data class HasPriority(val priority: Priority) : SearchExpr
}

data class ParsedDiemleafQuery(
    val rawQuery: String,
    val expr: SearchExpr,
    val notices: List<String> = emptyList(),
) {
    fun matches(doc: DiemleafSearchDocument): Boolean =
        DiemleafMasterSearchEngine.evaluate(expr, doc)
}

/**
 * Unified Tockslip (Android & macOS) + Sheafmark (macOS) + Diemleaf Recursive-Descent
 * Core Boolean & Master Search Operator Engine:
 * - Precedence: `( ... )` -> `-` / `NOT` -> `AROUND(N)` -> `AND` (or space) -> `OR` / `|`
 * - Fail-closed safety limits: 2,048 UTF-8 bytes max, 32 nesting levels max
 * - Zero disk logging (100% volatile RAM evaluation)
 */
object DiemleafMasterSearchEngine {

    const val MAX_QUERY_UTF8_BYTES = 2_048
    const val MAX_NESTING_DEPTH = 32

    private val ISO_DATE_REGEX = Regex("""^\d{4}[-/]\d{2}[-/]\d{2}$""")
    private val NUMERIC_RANGE_REGEX = Regex("""^\d+\.\.\d+$""")

    fun parse(rawInput: String): ParsedDiemleafQuery {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return ParsedDiemleafQuery(rawInput, SearchExpr.MatchAll)
        }
        if (rawInput.toByteArray(Charsets.UTF_8).size > MAX_QUERY_UTF8_BYTES) {
            return ParsedDiemleafQuery(
                rawQuery = rawInput,
                expr = SearchExpr.MatchNone,
                notices = listOf("Search query exceeds 2,048 UTF-8 byte safety limit."),
            )
        }

        // Support optional Sheafmark explicit `search:` directive prefix
        val effectiveQuery = if (trimmed.lowercase(Locale.ROOT).startsWith("search:")) {
            trimmed.substring("search:".length).trim()
        } else {
            trimmed
        }
        if (effectiveQuery.isEmpty()) {
            return ParsedDiemleafQuery(rawInput, SearchExpr.MatchAll)
        }

        val rawTokens = tokenize(effectiveQuery)
        val notices = mutableListOf<String>()
        val lexTokens = buildLexTokens(rawTokens, notices)
        if (lexTokens.isEmpty()) {
            val fallback = if (notices.isNotEmpty()) SearchExpr.MatchAll else SearchExpr.MatchAll
            return ParsedDiemleafQuery(rawInput, fallback, notices)
        }

        val parser = RecursiveDescentParser(lexTokens)
        val ast = parser.parseRoot()
        if (parser.overflowed) {
            return ParsedDiemleafQuery(
                rawQuery = rawInput,
                expr = SearchExpr.MatchNone,
                notices = notices + "Query exceeds maximum parenthesis nesting depth ($MAX_NESTING_DEPTH).",
            )
        }
        return ParsedDiemleafQuery(
            rawQuery = rawInput,
            expr = ast ?: SearchExpr.MatchAll,
            notices = notices,
        )
    }

    fun matches(query: String, doc: DiemleafSearchDocument): Boolean =
        parse(query).matches(doc)

    fun evaluate(expr: SearchExpr, doc: DiemleafSearchDocument): Boolean {
        val ctx = EvalContext(doc)
        return evalInContext(expr, ctx)
    }

    private fun evalInContext(expr: SearchExpr, ctx: EvalContext): Boolean = when (expr) {
        SearchExpr.MatchAll -> true
        SearchExpr.MatchNone -> false
        is SearchExpr.And -> evalInContext(expr.left, ctx) && evalInContext(expr.right, ctx)
        is SearchExpr.Or -> evalInContext(expr.left, ctx) || evalInContext(expr.right, ctx)
        is SearchExpr.Not -> !evalInContext(expr.inner, ctx)
        is SearchExpr.Term -> ctx.matchesTerm(expr.value)
        is SearchExpr.Phrase -> ctx.matchesPhrase(expr.phrase)
        is SearchExpr.Prefix -> ctx.matchesPrefix(expr.stem)
        is SearchExpr.Around -> ctx.matchesAround(expr.left, expr.right, expr.distance)
        SearchExpr.HasTag -> ctx.doc.tags.isNotEmpty()
        is SearchExpr.Tag -> ctx.matchesTag(expr.pattern, expr.isPrefix)
        is SearchExpr.InTitle -> ctx.matchesInTitle(expr.value, expr.isPrefix)
        is SearchExpr.Filename -> ctx.matchesFilename(expr.value, expr.isPrefix)
        is SearchExpr.FileExtension -> ctx.matchesExtension(expr.ext)
        is SearchExpr.AfterDate -> ctx.doc.dateIso.length == 10 && ctx.doc.dateIso >= expr.isoDate
        is SearchExpr.BeforeDate -> ctx.doc.dateIso.length == 10 && ctx.doc.dateIso <= expr.isoDate
        SearchExpr.IsPinned -> ctx.doc.isPinned
        SearchExpr.IsCloudPrivate -> ctx.doc.isCloudPrivate
        SearchExpr.IsEvent -> ctx.doc.kind == ItemKind.EVENT || ctx.doc.kind == ItemKind.TIME_BLOCK
        SearchExpr.IsReminder -> ctx.doc.kind == ItemKind.REMINDER
        SearchExpr.IsUnscheduled -> ctx.doc.isUnscheduled
        SearchExpr.IsCompleted -> ctx.doc.isCompleted
        SearchExpr.IsOpen -> !ctx.doc.isCompleted
        SearchExpr.IsRepeating -> ctx.doc.isRepeating
        is SearchExpr.HasPriority -> ctx.doc.priority == expr.priority
    }

    private class EvalContext(val doc: DiemleafSearchDocument) {
        val headers: List<String> by lazy { extractAtxHeaders(doc.body) }
        val loweredTitleAndHeaders: List<String> by lazy {
            val slug = doc.relativePath.substringAfterLast('/').substringBeforeLast('.')
            listOf(normalizeLower(doc.title), normalizeLower(slug)) + headers.map { normalizeLower(it) }
        }
        val loweredRelativePath: String by lazy { normalizeLower(doc.relativePath) }
        val loweredFilename: String by lazy { normalizeLower(doc.relativePath.substringAfterLast('/')) }
        val loweredCombined: String by lazy {
            val tagBlob = doc.tags.joinToString(" ") { "#$it $it" }
            normalizeLower("${doc.title}\n${doc.body}\n${doc.relativePath}\n$tagBlob")
        }
        val normalizedPhraseSpace: String by lazy {
            loweredCombined.split(Regex("""\s+""")).filter { it.isNotEmpty() }.joinToString(" ")
        }
        val loweredWords: List<String> by lazy {
            loweredCombined.split(Regex("""[^\p{L}\p{N}_-]+""")).filter { it.isNotEmpty() }
        }

        fun matchesTerm(raw: String): Boolean {
            val needle = normalizeLower(raw)
            if (needle.isEmpty()) return true
            return loweredCombined.contains(needle)
        }

        fun matchesPhrase(raw: String): Boolean {
            val needle = normalizeLower(raw)
                .split(Regex("""\s+"""))
                .filter { it.isNotEmpty() }
                .joinToString(" ")
            if (needle.isEmpty()) return true
            return normalizedPhraseSpace.contains(needle)
        }

        fun matchesPrefix(rawStem: String): Boolean {
            val stem = normalizeLower(rawStem)
            if (stem.isEmpty()) return true
            return loweredWords.any { it.startsWith(stem) }
        }

        fun matchesAround(leftRaw: String, rightRaw: String, distance: Int): Boolean {
            val left = normalizeLower(leftRaw)
            val right = normalizeLower(rightRaw)
            if (left.isEmpty() || right.isEmpty()) return true
            val leftPos = mutableListOf<Int>()
            val rightPos = mutableListOf<Int>()
            loweredWords.forEachIndexed { idx, w ->
                if (w == left || w.startsWith(left)) leftPos.add(idx)
                if (w == right || w.startsWith(right)) rightPos.add(idx)
            }
            val maxDelta = maxOf(1, distance + 1)
            for (l in leftPos) {
                for (r in rightPos) {
                    if (kotlin.math.abs(l - r) <= maxDelta) return true
                }
            }
            return false
        }

        fun matchesTag(patternRaw: String, isPrefix: Boolean): Boolean {
            val clean = DiemleafSearchDocument.normalizeTag(patternRaw)
            if (clean.isEmpty()) return doc.tags.isNotEmpty()
            return if (isPrefix) {
                doc.tags.any { it.startsWith(clean) }
            } else {
                clean in doc.tags
            }
        }

        fun matchesInTitle(raw: String, isPrefix: Boolean): Boolean {
            val needle = normalizeLower(raw)
            if (needle.isEmpty()) return true
            return if (isPrefix) {
                loweredTitleAndHeaders.any { h ->
                    h.split(Regex("""[^\p{L}\p{N}_-]+""")).any { it.startsWith(needle) }
                }
            } else {
                loweredTitleAndHeaders.any { it.contains(needle) }
            }
        }

        fun matchesFilename(raw: String, isPrefix: Boolean): Boolean {
            val needle = normalizeLower(raw)
            if (needle.isEmpty()) return true
            return if (isPrefix) {
                loweredFilename.startsWith(needle) || loweredRelativePath.contains(needle)
            } else {
                loweredFilename.contains(needle) || loweredRelativePath.contains(needle)
            }
        }

        fun matchesExtension(rawExt: String): Boolean {
            val clean = normalizeLower(rawExt).trim('.')
            if (clean.isEmpty()) return true
            return loweredRelativePath.endsWith(".$clean")
        }
    }

    private fun extractAtxHeaders(body: String): List<String> {
        if (body.isEmpty()) return emptyList()
        val out = mutableListOf<String>()
        for (line in body.lineSequence()) {
            val trimmed = line.trimEnd()
            var hashes = 0
            while (hashes < trimmed.length && trimmed[hashes] == '#') hashes++
            if (hashes in 1..6 && hashes < trimmed.length && (trimmed[hashes] == ' ' || trimmed[hashes] == '\t')) {
                val title = trimmed.substring(hashes).trim()
                if (title.isNotEmpty()) out.add(title)
            }
        }
        return out
    }

    private fun normalizeLower(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

    private sealed interface LexToken {
        data object LParen : LexToken
        data object RParen : LexToken
        data object AndOp : LexToken
        data object OrOp : LexToken
        data object NotOp : LexToken
        data class Atom(val expr: SearchExpr) : LexToken
    }

    private fun tokenize(input: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < input.length) {
            val ch = input[i]
            when {
                ch == '"' -> {
                    inQuotes = !inQuotes
                    current.append(ch)
                }
                ch == '|' && !inQuotes -> {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                    result.add("|")
                }
                (ch == '(' || ch == ')') && !inQuotes -> {
                    val curStr = current.toString()
                    if (curStr.equals("AROUND", ignoreCase = true) && ch == '(') {
                        current.append(ch)
                    } else if (curStr.uppercase(Locale.ROOT).startsWith("AROUND(") && ch == ')') {
                        current.append(ch)
                        result.add(current.toString())
                        current.clear()
                    } else if (curStr == "-" && ch == '(') {
                        result.add("-")
                        current.clear()
                        result.add("(")
                    } else {
                        if (current.isNotEmpty()) {
                            result.add(curStr)
                            current.clear()
                        }
                        result.add(ch.toString())
                    }
                }
                ch.isWhitespace() && !inQuotes -> {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
            i++
        }
        if (current.isNotEmpty()) {
            result.add(current.toString())
        }
        return result
    }

    private fun buildLexTokens(rawTokens: List<String>, notices: MutableList<String>): List<LexToken> {
        val out = mutableListOf<LexToken>()
        var i = 0
        while (i < rawTokens.size) {
            val tok = rawTokens[i]
            val lower = tok.lowercase(Locale.ROOT)

            // Proximity: termA AROUND(N) termB
            if (i + 2 < rawTokens.size &&
                tok !in setOf("(", ")", "AND", "OR", "NOT", "|", "-")
            ) {
                val dist = parseAroundDistance(rawTokens[i + 1])
                if (dist != null) {
                    val left = stripQuotes(tok)
                    val right = stripQuotes(rawTokens[i + 2])
                    if (left.isNotEmpty() && right.isNotEmpty()) {
                        out.add(LexToken.Atom(SearchExpr.Around(left, right, dist)))
                        i += 3
                        continue
                    }
                }
            }

            when (tok) {
                "(" -> {
                    out.add(LexToken.LParen)
                    i++
                    continue
                }
                ")" -> {
                    out.add(LexToken.RParen)
                    i++
                    continue
                }
                "AND" -> {
                    out.add(LexToken.AndOp)
                    i++
                    continue
                }
                "OR", "|" -> {
                    out.add(LexToken.OrOp)
                    i++
                    continue
                }
                "NOT" -> {
                    out.add(LexToken.NotOp)
                    i++
                    continue
                }
                "-" -> {
                    if (i + 1 < rawTokens.size && rawTokens[i + 1] == "(") {
                        out.add(LexToken.NotOp)
                    }
                    i++
                    continue
                }
            }

            if (lower.startsWith("define:") || lower.startsWith("allintitle:") ||
                lower.startsWith("allintext:") || lower.startsWith("allinurl:")
            ) {
                val prefix = tok.substringBefore(':')
                notices.add("Operator '$prefix:' is not supported in local search.")
                i++
                continue
            }
            if (NUMERIC_RANGE_REGEX.matches(tok)) {
                notices.add("Numeric range '$tok' is not supported; use after:YYYY-MM-DD or before:YYYY-MM-DD.")
                i++
                continue
            }
            if (tok.startsWith("*") && tok.length > 1) {
                notices.add("Leading wildcard '$tok' is not supported; use trailing prefix 'term*'.")
                i++
                continue
            }

            val isNegated = tok.startsWith("-") && tok.length > 1
            val effectiveTok = if (isNegated) tok.substring(1) else tok
            val parsedAtom = parseAtomicToken(effectiveTok, isNegated, notices)
            if (parsedAtom != null) {
                out.add(LexToken.Atom(if (isNegated) SearchExpr.Not(parsedAtom) else parsedAtom))
            }
            i++
        }
        return out
    }

    private fun parseAtomicToken(
        token: String,
        isNegated: Boolean,
        notices: MutableList<String>,
    ): SearchExpr? {
        val lower = token.lowercase(Locale.ROOT)

        when (lower) {
            "has:tag", "has:tags", "is:tagged" -> return SearchExpr.HasTag
            "is:untagged", "has:notag", "has:notags" -> return SearchExpr.Not(SearchExpr.HasTag)
            "is:pinned", "is:starred", "is:flagged" -> return SearchExpr.IsPinned
            "is:private", "is:cloud-private", "is:cloud_private", "is:local" -> return SearchExpr.IsCloudPrivate
            "is:event", "is:calendar", "kind:event" -> return SearchExpr.IsEvent
            "is:reminder", "kind:reminder" -> return SearchExpr.IsReminder
            "is:unscheduled", "kind:unscheduled" -> return SearchExpr.IsUnscheduled
            "is:completed", "is:done" -> return SearchExpr.IsCompleted
            "is:open", "is:active", "is:pending" -> return SearchExpr.IsOpen
            "is:repeating", "is:recurring", "has:repeat" -> return SearchExpr.IsRepeating
            "priority:high" -> return SearchExpr.HasPriority(Priority.HIGH)
            "priority:medium" -> return SearchExpr.HasPriority(Priority.MEDIUM)
            "priority:low" -> return SearchExpr.HasPriority(Priority.LOW)
            "priority:none" -> return SearchExpr.HasPriority(Priority.NONE)
        }

        if (lower.startsWith("tag:")) {
            val rawVal = stripQuotes(token.substring("tag:".length)).trimStart('#')
            if (rawVal.isEmpty()) return null
            val isSlashWildcard = rawVal.endsWith("/*")
            val (pattern, isWildcard) = splitTrailingWildcard(rawVal)
            val cleanPattern = if (isSlashWildcard) {
                "${pattern.trimEnd('/')}/"
            } else {
                pattern.trim('/')
            }
            if (cleanPattern.isEmpty()) return null
            return SearchExpr.Tag(cleanPattern, isWildcard || isSlashWildcard)
        }

        if (token.startsWith("#") && token.length > 1) {
            val rawVal = stripQuotes(token.substring(1))
            val isSlashWildcard = rawVal.endsWith("/*")
            val (pattern, isWildcard) = splitTrailingWildcard(rawVal)
            val cleanPattern = if (isSlashWildcard) {
                "${pattern.trimEnd('/')}/"
            } else {
                pattern.trim('/')
            }
            if (cleanPattern.isEmpty()) return null
            return SearchExpr.Tag(cleanPattern, isWildcard || isSlashWildcard)
        }

        if (lower.startsWith("intitle:") || lower.startsWith("inheader:")) {
            val prefixLen = if (lower.startsWith("intitle:")) "intitle:".length else "inheader:".length
            val rawVal = stripQuotes(token.substring(prefixLen))
            if (rawVal.isEmpty()) return null
            val (v, isPre) = splitTrailingWildcard(rawVal)
            if (v.isEmpty()) return null
            return SearchExpr.InTitle(v, isPre)
        }

        if (lower.startsWith("filename:") || lower.startsWith("inpath:")) {
            val prefixLen = if (lower.startsWith("filename:")) "filename:".length else "inpath:".length
            val rawVal = stripQuotes(token.substring(prefixLen))
            if (rawVal.isEmpty()) return null
            val (v, isPre) = splitTrailingWildcard(rawVal)
            if (v.isEmpty()) return null
            return SearchExpr.Filename(v, isPre)
        }

        if (lower.startsWith("filetype:") || lower.startsWith("ext:")) {
            val prefixLen = if (lower.startsWith("filetype:")) "filetype:".length else "ext:".length
            val rawVal = stripQuotes(token.substring(prefixLen))
            if (rawVal.isEmpty()) return null
            return SearchExpr.FileExtension(rawVal)
        }

        if (lower.startsWith("after:")) {
            val rawVal = stripQuotes(token.substring("after:".length)).replace('/', '-')
            return if (ISO_DATE_REGEX.matches(rawVal)) {
                SearchExpr.AfterDate(rawVal)
            } else {
                notices.add("Invalid date '${if (isNegated) "-" else ""}$token'; expected after:YYYY-MM-DD.")
                null
            }
        }

        if (lower.startsWith("before:")) {
            val rawVal = stripQuotes(token.substring("before:".length)).replace('/', '-')
            return if (ISO_DATE_REGEX.matches(rawVal)) {
                SearchExpr.BeforeDate(rawVal)
            } else {
                notices.add("Invalid date '${if (isNegated) "-" else ""}$token'; expected before:YYYY-MM-DD.")
                null
            }
        }

        if (token.startsWith("\"") && token.endsWith("\"") && token.length >= 2) {
            val inner = stripQuotes(token)
            return if (inner.isEmpty()) null else SearchExpr.Phrase(inner)
        }

        if (token.endsWith("*") && token.length > 1 && !token.dropLast(1).contains("*")) {
            val stem = stripQuotes(token.dropLast(1))
            return if (stem.isEmpty()) null else SearchExpr.Prefix(stem)
        }

        val cleaned = stripQuotes(token)
        return if (cleaned.isEmpty()) null else SearchExpr.Term(cleaned)
    }

    private fun parseAroundDistance(token: String): Int? {
        val upper = token.uppercase(Locale.ROOT)
        if (!upper.startsWith("AROUND(") || !upper.endsWith(")")) return null
        val inner = upper.removePrefix("AROUND(").removeSuffix(")")
        val dist = inner.toIntOrNull() ?: return null
        return dist.takeIf { it in 1..100 }
    }

    private fun splitTrailingWildcard(raw: String): Pair<String, Boolean> =
        if (raw.endsWith("*") && raw.length > 1 && !raw.dropLast(1).contains("*")) {
            raw.dropLast(1) to true
        } else {
            raw to false
        }

    private fun stripQuotes(raw: String): String =
        raw.removeSurrounding("\"")

    private class RecursiveDescentParser(private val tokens: List<LexToken>) {
        private var pos = 0
        private var depth = 0
        var overflowed = false
            private set

        fun parseRoot(): SearchExpr? {
            var root: SearchExpr? = null
            while (pos < tokens.size && !overflowed) {
                if (tokens[pos] == LexToken.RParen) {
                    pos++
                    continue
                }
                val expr = parseOr()
                if (expr == null) {
                    pos++
                    continue
                }
                root = if (root == null) expr else SearchExpr.And(root, expr)
            }
            return root
        }

        private fun parseOr(): SearchExpr? {
            if (overflowed) return null
            var lhs = parseAnd() ?: return null
            while (!overflowed && pos < tokens.size && tokens[pos] == LexToken.OrOp) {
                pos++
                val rhs = parseAnd()
                if (rhs != null) {
                    lhs = SearchExpr.Or(lhs, rhs)
                }
            }
            return lhs
        }

        private fun parseAnd(): SearchExpr? {
            if (overflowed) return null
            var lhs = parseUnary() ?: return null
            while (!overflowed && pos < tokens.size) {
                val tok = tokens[pos]
                if (tok == LexToken.AndOp) {
                    pos++
                    val rhs = parseUnary()
                    if (rhs != null) lhs = SearchExpr.And(lhs, rhs)
                    continue
                }
                if (tok == LexToken.OrOp || tok == LexToken.RParen) break
                val rhs = parseUnary() ?: break
                lhs = SearchExpr.And(lhs, rhs)
            }
            return lhs
        }

        private fun parseUnary(): SearchExpr? {
            if (overflowed || pos >= tokens.size) return null
            if (tokens[pos] == LexToken.NotOp) {
                if (depth >= MAX_NESTING_DEPTH) {
                    overflowed = true
                    return null
                }
                depth++
                pos++
                val inner = parseUnary()
                depth--
                return inner?.let { SearchExpr.Not(it) }
            }
            return parsePrimary()
        }

        private fun parsePrimary(): SearchExpr? {
            if (overflowed || pos >= tokens.size) return null
            return when (val tok = tokens[pos]) {
                LexToken.LParen -> {
                    if (depth >= MAX_NESTING_DEPTH) {
                        overflowed = true
                        return null
                    }
                    depth++
                    pos++
                    val inner = parseOr()
                    depth--
                    if (pos < tokens.size && tokens[pos] == LexToken.RParen) {
                        pos++
                    }
                    inner
                }
                is LexToken.Atom -> {
                    pos++
                    tok.expr
                }
                else -> null
            }
        }
    }
}

data class SearchOperatorReferenceEntry(
    val category: String,
    val syntax: String,
    val insertTemplate: String,
    val behavior: String,
    val example: String,
)

/**
 * 100% static, offline, Zero-PII Search Operator & Command Reference + How To catalog
 * combining Tockslip (Android & macOS), Sheafmark (macOS), and Diemleaf schedule operators.
 */
object DiemleafSearchHelpCatalog {

    val operators: List<SearchOperatorReferenceEntry> = listOf(
        // Core Boolean (Tockslip + Sheafmark)
        SearchOperatorReferenceEntry(
            category = "Core Boolean",
            syntax = "term1 term2 / term1 AND term2",
            insertTemplate = "AND ",
            behavior = "Matches events, reminders, and notes containing all listed terms (case-insensitive).",
            example = "biology AND lab",
        ),
        SearchOperatorReferenceEntry(
            category = "Core Boolean",
            syntax = "term1 OR term2 (also |)",
            insertTemplate = "OR ",
            behavior = "Matches items containing either term (use uppercase OR or |).",
            example = "exam OR quiz",
        ),
        SearchOperatorReferenceEntry(
            category = "Core Boolean",
            syntax = "-term / -\"phrase\" / -( ... ) / NOT term",
            insertTemplate = "-",
            behavior = "Excludes items matching a term, exact phrase, operator, or parenthesized group (no space after -).",
            example = "(exam OR assignment) -draft",
        ),
        SearchOperatorReferenceEntry(
            category = "Core Boolean",
            syntax = "\"exact phrase\"",
            insertTemplate = "\"\"",
            behavior = "Matches the exact contiguous word sequence (case-insensitive).",
            example = "\"chemistry lab report\"",
        ),
        SearchOperatorReferenceEntry(
            category = "Core Boolean",
            syntax = "( ... )",
            insertTemplate = "()",
            behavior = "Controls Boolean evaluation precedence: ( ) -> - / NOT -> AROUND(N) -> AND -> OR.",
            example = "(math OR physics) -cancelled",
        ),
        // Wildcard & Proximity (Tockslip + Sheafmark)
        SearchOperatorReferenceEntry(
            category = "Wildcard & Proximity",
            syntax = "prefix*",
            insertTemplate = "*",
            behavior = "Trailing prefix stem truncation matching words beginning with prefix.",
            example = "stud*",
        ),
        SearchOperatorReferenceEntry(
            category = "Wildcard & Proximity",
            syntax = "term1 AROUND(N) term2",
            insertTemplate = "AROUND(5) ",
            behavior = "Matches when term1 and term2 appear within N words of each other (1 to 100).",
            example = "chapter AROUND(4) summary",
        ),
        // Tags & Triage (Tockslip + Sheafmark)
        SearchOperatorReferenceEntry(
            category = "Tags & Triage",
            syntax = "has:tag (alias: is:tagged)",
            insertTemplate = "has:tag",
            behavior = "Filters to items containing at least one #tag.",
            example = "has:tag after:2026-12-01",
        ),
        SearchOperatorReferenceEntry(
            category = "Tags & Triage",
            syntax = "-has:tag / is:untagged",
            insertTemplate = "is:untagged",
            behavior = "Filters to untagged items (zero tags — ideal for inbox triage).",
            example = "is:untagged",
        ),
        SearchOperatorReferenceEntry(
            category = "Tags & Triage",
            syntax = "tag:<name> / #<name>",
            insertTemplate = "tag:",
            behavior = "Matches a specific tag (supports prefix wildcards like tag:school* or tag:science/*).",
            example = "tag:school*",
        ),
        SearchOperatorReferenceEntry(
            category = "Tags & Triage",
            syntax = "-tag:<name> / -#<name>",
            insertTemplate = "-tag:",
            behavior = "Excludes items carrying a specific tag or tag prefix.",
            example = "has:tag -tag:archive",
        ),
        // Scoped Fields (Tockslip + Sheafmark)
        SearchOperatorReferenceEntry(
            category = "Scoped Fields",
            syntax = "intitle:<term> (alias: inheader:<term>)",
            insertTemplate = "intitle:",
            behavior = "Restricts match to the item title, Line 1, filename slug, and ATX Markdown headers (# .. ######).",
            example = "intitle:\"weekly review\"",
        ),
        SearchOperatorReferenceEntry(
            category = "Scoped Fields",
            syntax = "filename:<term> / inpath:<term>",
            insertTemplate = "filename:",
            behavior = "Matches against the .md vault filename or folder path (Calendar_Diemleaf, Reminders_Diemleaf, Unscheduled_Diemleaf).",
            example = "inpath:Calendar_Diemleaf",
        ),
        SearchOperatorReferenceEntry(
            category = "Scoped Fields",
            syntax = "filetype:<ext> / ext:<ext>",
            insertTemplate = "ext:md",
            behavior = "Matches vault note extension (such as md).",
            example = "ext:md",
        ),
        // Date, Schedule & Workspace Filters (Tockslip + Sheafmark + Diemleaf)
        SearchOperatorReferenceEntry(
            category = "Date & Schedule Filters",
            syntax = "after:YYYY-MM-DD",
            insertTemplate = "after:2026-12-01",
            behavior = "Filters to items scheduled or dated on or after YYYY-MM-DD.",
            example = "has:tag after:2026-12-01",
        ),
        SearchOperatorReferenceEntry(
            category = "Date & Schedule Filters",
            syntax = "before:YYYY-MM-DD",
            insertTemplate = "before:2026-12-31",
            behavior = "Filters to items scheduled or dated on or before YYYY-MM-DD.",
            example = "is:reminder before:2026-12-31",
        ),
        SearchOperatorReferenceEntry(
            category = "Date & Schedule Filters",
            syntax = "is:pinned / -is:pinned",
            insertTemplate = "is:pinned",
            behavior = "Filters to starred/pinned items (or excludes pinned items).",
            example = "is:pinned -is:completed",
        ),
        SearchOperatorReferenceEntry(
            category = "Date & Schedule Filters",
            syntax = "is:private (alias: is:cloud-private)",
            insertTemplate = "is:private",
            behavior = "Filters to local-only vault items on this device.",
            example = "is:private has:tag",
        ),
        SearchOperatorReferenceEntry(
            category = "Date & Schedule Filters",
            syntax = "is:event / is:reminder / is:unscheduled",
            insertTemplate = "is:event",
            behavior = "Filters by item type across Integrated, Pinned, Today, and Search views.",
            example = "is:event tag:exam",
        ),
        SearchOperatorReferenceEntry(
            category = "Date & Schedule Filters",
            syntax = "is:open / is:completed / is:repeating",
            insertTemplate = "is:repeating",
            behavior = "Filters by completion state or active repeat rule.",
            example = "is:open is:repeating",
        ),
        SearchOperatorReferenceEntry(
            category = "Date & Schedule Filters",
            syntax = "priority:high / priority:medium / priority:low",
            insertTemplate = "priority:high",
            behavior = "Filters reminders and events by priority level.",
            example = "is:reminder priority:high",
        ),
    )

    val quickInsertChips: List<Pair<String, String>> = listOf(
        "AND" to "AND ",
        "OR" to "OR ",
        "-exclude" to "-",
        "\"phrase\"" to "\"\"",
        "(group)" to "()",
        "prefix*" to "*",
        "AROUND(5)" to "AROUND(5) ",
        "has:tag" to "has:tag",
        "is:untagged" to "is:untagged",
        "tag:" to "tag:",
        "intitle:" to "intitle:",
        "filename:" to "filename:",
        "after:" to "after:",
        "before:" to "before:",
        "is:pinned" to "is:pinned",
        "is:repeating" to "is:repeating",
    )

    val howToGuideSections: List<Pair<String, String>> = listOf(
        "Filter, Search, Sort & Settings Inside Every Tab" to
            "Every Calendar, Reminders, and Integrated tab provides Filter, Search, Sort, and Settings buttons at the top:\n" +
            "- Filter: Access Today, Pinned, Tags (full-screen pane), and Unscheduled in one tap.\n" +
            "- Search: Run offline Tockslip and Sheafmark Boolean and Master Search commands in volatile memory with zero search-history logging.\n" +
            "- Sort: Order items by Date/Time Ascending or Date/Time Descending, alphabetically (A to Z or Z to A), or by date/recency (Oldest to Newest or Newest to Oldest). Undated items stay at the end of date/time sorts.\n" +
            "- Settings: Open app preferences, How To guides, and the Search Operator & Command Reference.",
        "Navigation & Dual Bottom Bar" to
            "Use the bottom row to switch between Calendar, Reminders, and Integrated list view. Tap the centered macOS-blue Quick Add button in the row directly above the bottom tabs to capture events, reminders, or unscheduled notes from anywhere. Selected buttons always display a plain-text tick symbol before the first character.",
        "Plain-Text-Only Sanctuary (No Auto-URLs or Graphical Emoji)" to
            "Diemleaf enforces 100% plain UTF-8 text across every field and screen. Web addresses remain inert plain text (never auto-converted into clickable phishing links), and ASCII sequences like ':)' remain literal characters (never auto-converted into graphical emojis or emoticons).",
        "Quick Add, English Number Words & Auto-Unscheduled" to
            "Type dates, times, durations, and repeat counts in digits or plain English words (for example: 'Biology study tomorrow at two thirty pm for forty five minutes repeat daily for five occurrences'). If you type text without any date or time and tap Save, your note is saved automatically into Unscheduled (Unscheduled_Diemleaf/).",
        "Set Time Number Pad, Alarms & Live Markdown Sync" to
            "In Set Time, tap the bottom-left keyboard icon to open the numeric keypad with Hour digits auto-highlighted; tap Minutes to auto-highlight Minutes. Audible and vibration alarms play for at most 5 minutes and adjust with your physical volume buttons. Single-instance Markdown folders (Calendar_Diemleaf, Reminders_Diemleaf, Unscheduled_Diemleaf, Settings_Diemleaf) sync bi-directionally with local storage or your chosen cloud folder via Android Storage Access Framework.",
        "What Commands to Type in the Search Box" to
            "Combine keywords and operators with no space after ':' or '-':\n" +
            "- Require all words: math study  or  math AND study\n" +
            "- Match either word: exam OR quiz  or  exam | quiz\n" +
            "- Exclude words or groups: assignment -draft  or  -(archive OR cancelled)\n" +
            "- Exact phrase: \"chemistry lab report\"\n" +
            "- Prefix stem wildcard: stud*  (matches study, student, studio)\n" +
            "- Word proximity: chapter AROUND(4) summary\n" +
            "- Tag triage: has:tag, is:untagged, -has:tag, tag:school*, #homework, -tag:archive\n" +
            "- Title & file path scope: intitle:\"weekly review\", filename:2026, inpath:Calendar_Diemleaf\n" +
            "- Dates & states: after:2026-12-01, before:2026-12-31, is:pinned, is:repeating, is:event, is:reminder, is:open, is:completed, priority:high",
    ).sortedBy { it.first.lowercase() }
}
