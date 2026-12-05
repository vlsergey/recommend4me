package io.github.vlsergey.recommend4me.task

import io.github.vlsergey.recommend4me.api.model.TaskKind
import org.springframework.core.convert.converter.Converter
import org.springframework.stereotype.Component

/**
 * A kind of task named in a request's parameter by its value of the API ("predictWorks"), as the interface sends it —
 * not by the name of its constant, which Spring would read by itself (`/api/tasks/task` answered 400 to every kind).
 */
@Component
class TaskKindParameter : Converter<String, TaskKind> {
    override fun convert(source: String): TaskKind = TaskKind.forValue(source)
}
