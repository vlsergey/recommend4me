package io.github.vlsergey.recommend4me.item

import io.github.vlsergey.recommend4me.api.model.CharacterRef
import io.github.vlsergey.recommend4me.api.model.FacetValueInfo
import io.github.vlsergey.recommend4me.api.model.ItemFacet
import io.github.vlsergey.recommend4me.api.model.ScaleStep
import io.github.vlsergey.recommend4me.api.model.SiteSaid
import io.github.vlsergey.recommend4me.api.model.TagGroupKey
import io.github.vlsergey.recommend4me.correction.CharacterMark
import io.github.vlsergey.recommend4me.correction.CharacterMarking
import io.github.vlsergey.recommend4me.correction.Corrected
import io.github.vlsergey.recommend4me.correction.FacetCorrection
import io.github.vlsergey.recommend4me.correction.MarkedTags
import io.github.vlsergey.recommend4me.database.Which
import io.github.vlsergey.recommend4me.i18n.I18nKeys
import io.github.vlsergey.recommend4me.source.FacetDef
import io.github.vlsergey.recommend4me.source.SourceStore
import io.github.vlsergey.recommend4me.suggestion.ModelValues
import io.github.vlsergey.recommend4me.tag.TagHierarchy
import io.github.vlsergey.recommend4me.tag.TagSort
import io.github.vlsergey.recommend4me.universe.FandomRepository
import io.github.vlsergey.recommend4me.universe.UniverseFacet
import io.github.vlsergey.recommend4me.value.ValueKey

/**
 * THE FACETS OF ONE WORK AS THE INTERFACE SHOWS THEM ([WorkValueReader.facets]): every value with its name, the user's
 * word on it, the model's chance of it, and whether the model gave it; [sources] what every site of the work says of a
 * field, for a form to show above it. What every facet of the work reads is read once here; a facet itself by [of].
 */
internal class ShownFacets(
    private val store: SourceStore,
    private val work: WorkValues,
    private val corrections: List<FacetCorrection>,
    private val names: Map<String, Map<ValueKey, String>>,
    private val sources: Map<String, List<SiteSaid>>,
    /** The facets shown with no value too: a value can be added to them. */
    private val empty: (FacetDef) -> Boolean,
    /**
     * The facets the work's values of are said all named, none offered besides, with who said it: an AI agent by its
     * name, null of the owner.
     */
    private val complete: Map<String, String?>,
    /** Whether a facet of tags is among those asked for. */
    ofTags: Boolean,
    /** Of values read already, what the catalogue says of them, null of one it says nothing of: facet to key to it. */
    private val described: Map<String, Map<ValueKey, String?>>,
    /** The marks of the work's characters: shown by them, their tags the work's by the hierarchy ([MarkedTags]). */
    marks: List<CharacterMark>,
) {
    private val shownMarks = CharacterMarking.shown(store, marks)
    // The tags the marks bring, as the hierarchy reads the answers: never answers of their own
    private val byMarks = MarkedTags.answers(store, marks)
    private val base = withGiven(ModelValues.of(store.schema, work.site, work.chances))
    // A tag under another gives the work the other too, shown as such; a tag the user said it has
    // not hides every tag under it ([TagHierarchy]) — read only of the facets of tags asked for
    private val hierarchies = if (!ofTags) emptyMap() else store.hierarchies()
    // The tags the user ignores: never given or offered to mark — shown only where the user answered on them
    private val ignoredTags = if (!ofTags) emptyMap() else store.ignoredTags()
    private val single = store.schema.facets.filter { it.single }.map { it.key }.toSet()
    private val plain = Corrected.facets(base, corrections, single)
    private val corrected = TagHierarchy.corrected(base, corrections + byMarks, hierarchies, single)
    private val said = corrections.filter { it.added }.groupBy({ it.facet }, { it.key.text })

    /**
     * The [values] with those the list keeps the work given ([WorkValues.given]) — but a value the user added: the
     * user's word, not the model's.
     */
    private fun withGiven(values: Map<String, List<ValueKey>>): Map<String, List<ValueKey>> {
        val given = work.given ?: return values
        val added = corrections.filter { it.added }.map { it.facet to it.key }.toSet()
        val out = LinkedHashMap(values)
        given.forEach { (facet, keys) ->
            val more = keys.filter { (facet to it) !in added }
            if (more.isNotEmpty()) out[facet] = (out[facet].orEmpty() + more).distinct()
        }
        return out
    }

    /**
     * Of the characters [keys] of the [facet] — a facet of characters —, those merged into each ([CharacterMerging]),
     * by their names: the work's answers on them are read as answers on it. Read by their keys alone; none of another
     * facet.
     */
    private fun mergedInto(facet: String, keys: Collection<ValueKey>): Map<Long, List<CharacterRef>> {
        val absorbed =
            if (facet in UniverseFacet.CHARACTER_FACETS)
                store.characterMerging.absorbedOf(keys.mapNotNull { it.character })
            else emptyMap()
        val named =
            if (absorbed.isEmpty()) emptyMap()
            else store.namesOfValues(facet, absorbed.values.flatten().map(ValueKey::Character))
        return absorbed.mapValues { (_, characters) ->
            characters.map { CharacterRef(number = it, name = named.getValue(ValueKey.Character(it))) }
        }
    }

    /** The facet [def] as shown; null when it has nothing to show and is not one shown empty. */
    fun of(def: FacetDef): ItemFacet? = Facet(def).shown()

    /** One facet of the work: its values, those the user rejected and those offered to add. */
    private inner class Facet(private val def: FacetDef) {
        private val hierarchy = hierarchies[def.key]
        private val negated =
            hierarchy
                ?.let { h ->
                    corrections
                        .filter { it.facet == def.key && !it.added }
                        .flatMap { c -> listOf(c.key) + c.key.tag?.let(h::descendants).orEmpty().map(ValueKey::Tag) }
                        .toSet()
                }
                .orEmpty()
        private val implied = corrected[def.key].orEmpty().toSet() - plain[def.key].orEmpty().toSet()
        // A character of the work's other facet of characters is not shown here at all
        private val out =
            UniverseFacet.leftOut(def.key, { f -> corrected[f].orEmpty().map { it.text } }, { said[it].orEmpty() })
                .mapNotNullTo(HashSet()) { store.kinds.read(def.key, it) }
        private val siteKeys = work.site[def.key].orEmpty().toSet()
        private val bySite = work.bySite[def.key].orEmpty()
        private val fromSite = bySite.keys
        private val answered = corrections.filter { it.facet == def.key }.map { it.key }.toSet()
        // Of the tags shown by a tag under them, those above one the user said the work has: the work's while that
        // answer is, no answer of their own; one above only the site's or the model's tag takes the user's yes and no
        private val impliedByAnswer =
            hierarchy
                ?.expand(def.key, (corrections + byMarks).filter { it.facet == def.key })
                ?.filter { it.added && it.key !in answered }
                ?.map { it.key }
                ?.toSet()
                .orEmpty()
        private val ignored = ignoredTags[def.key].orEmpty()
        // The chances of a facet the model works on now: none of one it no longer does
        private val own = if (def.suggest || def.infer) work.chances?.get(def.key).orEmpty() else emptyMap()
        private val ofTags = def.key in store.tagFacets
        // Of a facet of tags, the group and the universes of every tag the work's values, answers, sites' tags and
        // chances name, read by their keys: a tag not in the dictionary has none
        private val sorts =
            if (!ofTags) emptyMap()
            else
                store.tags.sorts.of(
                    Which.of(
                        (corrected[def.key].orEmpty() + answered + fromSite + own.keys).mapNotNull { it.tag }.distinct()
                    )
                )
        private val keys = (corrected[def.key].orEmpty() - out).filter { offerable(it) && inDictionary(it) }
        private val had = base[def.key].orEmpty().toSet()
        // Every value the user rejected is shown crossed out — offered or given, it stays in its place
        private val removed =
            corrections
                .filter { it.facet == def.key && !it.added && it.key !in out && inDictionary(it.key) }
                .map { it.key }
        private val added = corrections.filter { it.facet == def.key && it.added }.associate { it.key to it.name }
        // Who answered on a value: an AI agent's name, none of the owner's
        private val saidBy = corrections.filter { it.facet == def.key }.associate { it.key to it.saidBy }
        private val offered = if (offers()) offeredValues() else emptyList()

        /** A value shown to mark: none the user ignores, the site's or not, but those answered on. */
        private fun offerable(key: ValueKey) = key !in ignored || key in answered

        /**
         * Whether the value [key] is one the work is shown or offered with at all: of a facet of tags, a tag of the
         * dictionary ([sorts]) — never a word answered before the tags were normative, nor a tag merged into another
         * since the model kept was fitted, which names it till it is fitted again.
         */
        private fun inDictionary(key: ValueKey) = !ofTags || key.tag?.let(sorts::containsKey) == true

        /**
         * Whether the facet offers values to add: one of the layer the model works out, not said to have no other
         * values, and — of a facet of one value — not one that has it: another one added takes its place.
         */
        private fun offers(): Boolean {
            val worked = def.infer && def.editable
            val filled = def.single && keys.isNotEmpty()
            return worked && def.key !in complete.keys && !filled
        }

        /**
         * Of a facet of the layer the model works out: every value the site gives the work — a tag of the site bound to
         * it — it is not shown with and the user has not answered on, whatever its chance: the site's word, none
         * hidden; then the likeliest values the work is not shown with, the user has not answered on and the site does
         * not give — to make at least so many, of a facet of tags of each group of them ([sorts]).
         */
        private fun offeredValues(): List<ValueKey> {
            val shown = keys.toSet()
            fun open(key: ValueKey) = key !in out && key !in negated && key !in ignored && inDictionary(key)
            val ofSites =
                fromSite
                    .filter { it !in shown && it !in answered && open(it) }
                    .sortedByDescending { own[it]?.chance ?: -1.0 }
            return ofSites +
                ModelValues.offered(
                    own.filterValues { !it.had && open(it.key) }.mapValues { it.value.chance },
                    shown = shown,
                    answered = answered,
                    fromSite = fromSite,
                    groupOf = { key -> key.tag?.let(sorts::get)?.group },
                )
        }

        /** The facet as shown; null of one with nothing to show that is not shown empty. */
        fun shown(): ItemFacet? {
            val nothing = keys.isEmpty() && removed.isEmpty() && offered.isEmpty()
            // A facet said to have no other values is shown with none too: the answer is there to take back
            return if (!empty(def) && nothing && def.key !in complete.keys) null else item()
        }

        /** The facet with its values, their names and descriptions read in one go. */
        private fun item(): ItemFacet {
            // The value's own name — a tag's as the user and the sites name it — the name the answer was given with
            // only of a value nothing else names
            // The names of the values the caller did not read — a site's tags bound to tags of the layer
            // offered, a tag above one of the work's — in one read
            val unnamed = (keys + offered).filter { names[def.key]?.containsKey(it) != true }
            val more = if (unnamed.isEmpty()) emptyMap() else store.namesOfValues(def.key, unnamed)
            fun name(key: ValueKey) = names[def.key]?.get(key) ?: more[key] ?: added[key] ?: key.text
            // What the catalogue says of a universe or a character shown: of those not read already, one read of the
            // facet's
            val given = described[def.key].orEmpty()
            val read = store.descriptions(def.key, (keys + offered + removed).filter { it !in given })
            // Of a character, those merged into it, by their names: shown in its title, each parted from it again
            val merged = mergedInto(def.key, keys + offered + removed)
            // Of a facet of tags, the group of every tag shown and the universe it is of ([sorts])
            fun info(key: ValueKey, corrected: FacetValueInfo.Corrected?, offer: Boolean = false) =
                valueInfo(key, name(key), given[key] ?: read[key], corrected, offer)
                    .copy(merged = key.character?.let(merged::get))
                    .withSort(key.tag?.let(sorts::get))
            return ItemFacet(
                facet = def.key,
                labelKey = I18nKeys.facetLabel(store.id, def),
                editable = def.editable,
                tags = (def.key in store.tagFacets).takeIf { it },
                propertyValues =
                    ordered(
                        keys.map { k -> info(k, answerOn(k)) } +
                            offered.map { info(it, null, offer = true) } +
                            removed.map { info(it, FacetValueInfo.Corrected.REMOVED) }
                    ),
                said = sources[def.key],
                complete = (def.key in complete.keys).takeIf { it },
                completeSaidBy = complete[def.key],
                single = def.single.takeIf { it },
                completable = def.completable.takeIf { it },
                steps = steps(),
            )
        }

        /**
         * The user's word on a value the work is shown with: added, or confirmed when the site, a draft of the site's
         * word or the model gave it — the model even when the user's answer has since made it the work's own, no longer
         * the model's to give.
         */
        private fun answerOn(key: ValueKey): FacetValueInfo.Corrected? {
            val given = key in had || own[key]?.let { it.likely == true || it.draftedFrom != null } == true
            return when {
                key !in added -> null
                given -> FacetValueInfo.Corrected.CONFIRMED
                else -> FacetValueInfo.Corrected.ADDED
            }
        }

        /** One value as shown: [corrected] the user's word on it, [offer] whether it is offered to add. */
        private fun valueInfo(
            key: ValueKey,
            name: String,
            description: String?,
            corrected: FacetValueInfo.Corrected?,
            offer: Boolean,
        ): FacetValueInfo {
            // Drafted, unanswered: the site's value it was drafted from, not the model's word
            val draftedFrom = work.chances?.get(def.key)?.get(key)?.draftedFrom?.takeIf { corrected == null && !offer }
            return FacetValueInfo(
                key = key.text,
                // Of the tags, the number an answer names the tag by
                tag = key.tag,
                // Of the universes, the number an answer names the universe by
                universe = key.universe,
                // Of the characters and the pairings, the numbers an answer names them by
                character = key.character,
                pairing = key.pairing?.toList(),
                name = name,
                nameKey = store.nameKey(def.key, key),
                corrected = corrected,
                chance = own[key]?.chance,
                likely = own[key]?.likely,
                inferred = (key in had && key !in siteKeys && draftedFrom == null).takeIf { it },
                draftedFrom = draftedFrom,
                offered = offer.takeIf { it },
                fromSite = (def.infer && key in fromSite).takeIf { it },
                sites = bySite[key]?.takeIf { def.infer },
                implied = (key in implied).takeIf { it },
                impliedByAnswer = (key in implied && key in impliedByAnswer).takeIf { it },
                description = description,
                saidBy = saidBy[key].takeIf { corrected != null },
                marks = shownMarks.of(def.key, key.text),
            )
        }

        /** The value with the group of its tag and the universe the tag is of ([sort]); as it is of no tag. */
        private fun FacetValueInfo.withSort(sort: TagSort?): FacetValueInfo =
            if (sort == null) this
            else
                copy(
                    group = TagGroupKey.forValue(sort.group),
                    tagUniverses = sort.universeIds.map(FandomRepository::value).takeIf { it.isNotEmpty() },
                )

        /**
         * In the order shown: the work's values and those rejected, then the site's values only offered, then the
         * model's offers; in each the likeliest first — a value with no chance after them — and a tag above another
         * before it ([TagHierarchy.parentsFirst]); the pages keep it.
         */
        private fun ordered(values: List<FacetValueInfo>): List<FacetValueInfo> =
            values
                .sortedWith(
                    compareBy<FacetValueInfo> { if (it.offered != true) 0 else if (it.fromSite == true) 1 else 2 }
                        .thenByDescending { it.chance ?: -1.0 }
                )
                .let { sorted -> hierarchy?.parentsFirst(sorted) { it.tag } ?: sorted }

        /** Of a scale every step, with the model's chance of it and whether the site lets it; null of no scale. */
        private fun steps(): List<ScaleStep>? =
            def.standard
                ?.takeIf { it.ordered }
                ?.let { scale ->
                    val allowed = work.lets[def.key].orEmpty()
                    scale.values.orEmpty().map { v ->
                        ScaleStep(
                            v.key,
                            v.modelName,
                            allowed.isEmpty() || v.key in allowed,
                            I18nKeys.standardValueOf(scale, v.key),
                            store.kinds.read(def.key, v.key)?.let(own::get)?.chance,
                        )
                    }
                }
    }
}
