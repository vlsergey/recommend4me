package io.github.vlsergey.recommend4me

import io.github.vlsergey.recommend4me.suggestion.SuggestionTaskFile
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * THE TASK THE MODEL OF THE CHARACTERS IS HANDED, as the test of the universes ([SiteUniversesTest]) made it and the
 * fitting kept it in the folder of the tasks (`recommend4me.suggestion.tasks-folder`): the pilots of the universe and
 * the knights said of no universe, every one said all named, two pilots said one work.
 */
internal object CharactersTask {
    /**
     * Of the task of the characters of the [source] kept in the [tasksFolder] — the works named by [idOf] — the items
     * of one work held out together (#51), and "no other" saying no of the characters a work may have alone (#46): of
     * its universe's and the original ones, never of a character of the dictionary a knight said of no universe could
     * not have whatever its texts say.
     */
    fun check(tasksFolder: String, source: String, idOf: (String) -> Long) {
        val task = SuggestionTaskFile.read(Path.of(tasksFolder, "$source-characters-0.task.gz"))
        val ids = task.itemIds.toList()
        // The user's answers on the work label both items alike
        assertEquals(
            task.foldKeys[ids.indexOf(idOf("p4"))],
            task.foldKeys[ids.indexOf(idOf("p5"))],
            "the folds of p4 and p5, one work",
        )
        (0 until PILOTS)
            .flatMap { listOf("p$it", "q$it") }
            .forEach { work ->
                val row = ids.indexOf(idOf(work))
                val may = assertNotNull(task.allowed[row], "what $work may have").toSet()
                val rejected = task.rejected[row].toList()
                assertTrue(rejected.all { it in may }, "$work rejects $rejected, of $may")
            }
    }

    /** The pilots, and the knights, the user answered on. */
    private const val PILOTS = 6
}
