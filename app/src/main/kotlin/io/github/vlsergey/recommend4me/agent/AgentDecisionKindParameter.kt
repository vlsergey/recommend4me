package io.github.vlsergey.recommend4me.agent

import io.github.vlsergey.recommend4me.api.model.AgentDecisionKind
import org.springframework.core.convert.converter.Converter
import org.springframework.stereotype.Component

/**
 * A kind of the agents' decisions named in a request's parameter by its value of the API ("statementMatched"), as the
 * agents send it — not by the name of its constant, which Spring would read by itself (`/api/agents/decisions?kind=`
 * answered 400 to every kind).
 */
@Component
class AgentDecisionKindParameter : Converter<String, AgentDecisionKind> {
    override fun convert(source: String): AgentDecisionKind = AgentDecisionKind.forValue(source)
}
