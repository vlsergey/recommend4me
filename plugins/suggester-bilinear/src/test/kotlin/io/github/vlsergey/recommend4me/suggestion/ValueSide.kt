package io.github.vlsergey.recommend4me.suggestion

/**
 * The value side of the task, of no item: what a model is made of beside what was fitted. As the application hands it
 * over: of no input block — the blocks are the portions' items'.
 */
internal fun SuggestionTask.valueSide(): SuggestionTask =
    ofItems(IntArray(0)).let { side ->
        SuggestionTask(
            side.itemIds,
            emptyList(),
            side.values,
            side.valueKeys,
            side.assigned,
            side.confirmed,
            side.rejected,
            side.context,
            side.contextKeys,
            side.allowed,
            side.groupings,
            side.lackWeight,
            side.examples,
            side.hints,
            side.hintTexts,
            side.drafts,
            side.draftWeight,
            side.barred,
        )
    }
