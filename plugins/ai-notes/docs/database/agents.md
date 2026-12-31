# The notes and decisions of the AI agents: `agents`

`agents.mv.db`, the database of the plugin `ai-notes` (`PluginDatabase`) — how the tags of the dictionaries and the
answers on the works came to be ([tagging](../../../../docs/tagging.md)):
what the AI readers said the works have, the digests of their portions, what is known of the universes' canons, what the
agents keep in mind of the tags and the universes, every decision the agents made by the rules of the dictionary. The
dictionaries keep the results alone — the tags made and the answers on the works, the same rows the user's own work
makes. No key refers to another database: a work, a tag, a
universe is named by its number in the dictionaries, and the code moves these rows as a foreign key would (a work merged
or an item taken out, an item gone, tags merged, universes merged — told by the application's events). Backed up on
every start with the user's own data.

| Table | What it holds |
|---|---|
| `work_statement` | what an AI reader said a work has, in its words: of the normalized work, of a field of it (the tags, the main or the secondary characters, the pairings), of a group of the tags, the role of a character in a portion of the work; the words quoted, the item, its part, the place as shown and the address opening it at the quote; the reader; what the matcher proposed when no value says it |
| `work_statement_value` | the values of the statement's field the matcher found saying it (`has`) or ruled out by it (not `has`, with `why`) — a tag by its number, a character by its value —: each answered on the work as the user's are, in the dictionaries, the work having it or not |
| `work_digest` | the digest of a portion of an item of a work: the parts it covers, as the source keeps them |
| `universe_fact` | what an AI knows of a universe's canon — an event, a place, an era, a term by its canon name — in the canon's order, the address it rests on, the tag made of it |
| `dictionary_note` | what an AI keeps in mind of a tag or of a universe — what it means, what it is of, how it is told apart — and where that was learnt: of one of them, by its number |
| `agent_decision` | every decision an agent made by the rules of the dictionary: its kind, the keys decided of and what was decided (JSON), the rule and the version of the instruction, why, the reviewer's verdict, when a later one undid it |
| `work_field_decision` | a field marked complete, linked to its decision even when no statements exist. The normalized work, field and date identify one mark. Both works retain the link after a split. |
| `statement_decision` | Each statement number in a decision's subject, once per decision. The journal keeps this link after a statement is removed. Only surviving statements link the decision to a work. |

The diagram is made of the migrations by `PluginDatabaseTest` of the application: change it with them.

```mermaid
erDiagram
    agent_decision {
        BIGINT id PK
        VARCHAR kind
        VARCHAR subject
        VARCHAR decision
        VARCHAR rule
        VARCHAR rule_version
        VARCHAR why "null"
        VARCHAR agent
        VARCHAR reviewed "null"
        VARCHAR reviewer "null"
        TIMESTAMPTZ decided_at
        TIMESTAMPTZ undone_at "null"
    }
    dictionary_note {
        BIGINT id PK
        BIGINT tag "null"
        BIGINT universe "null"
        VARCHAR text
        VARCHAR source "null"
        VARCHAR agent
        TIMESTAMPTZ said_at
    }
    statement_decision {
        BIGINT statement PK
        BIGINT decision PK, FK
    }
    universe_fact {
        BIGINT id PK
        BIGINT fandom
        VARCHAR tag_group
        VARCHAR name
        VARCHAR text "null"
        INTEGER ordinal "null"
        VARCHAR when_said "null"
        VARCHAR source "null"
        VARCHAR quote "null"
        BIGINT tag "null"
        VARCHAR reader
        TIMESTAMPTZ said_at
    }
    work_digest {
        BIGINT id PK
        BIGINT work
        VARCHAR source
        BIGINT item
        VARCHAR first_part
        VARCHAR last_part
        VARCHAR text
        VARCHAR reader
        TIMESTAMPTZ said_at
    }
    work_field_decision {
        BIGINT work PK
        VARCHAR facet PK
        TIMESTAMPTZ completed_at PK
        BIGINT decision FK
    }
    work_statement {
        BIGINT id PK
        BIGINT work
        VARCHAR facet
        VARCHAR tag_group "null"
        VARCHAR role "null"
        VARCHAR text
        VARCHAR quote "null"
        VARCHAR source "null"
        BIGINT item "null"
        VARCHAR part "null"
        VARCHAR place "null"
        VARCHAR url "null"
        VARCHAR reader
        TIMESTAMPTZ said_at
        VARCHAR proposed "null"
    }
    work_statement_value {
        BIGINT statement PK, FK
        VARCHAR value PK
        TIMESTAMPTZ matched_at
        BOOLEAN has
        VARCHAR why "null"
    }
    agent_decision ||--o{ statement_decision : "decision"
    agent_decision ||--o{ work_field_decision : "decision"
    work_statement ||--o{ work_statement_value : "statement"
```
