# A source's corrections: `corrections`

`sources/<source>/corrections.mv.db` — The user's word on the passages of the texts of one source's works. Backed up on every start. The user's word on values and fields, and which works are one or related, stand on the normalized works, in the [dictionaries](dictionaries.md).

| Table | What it holds |
|---|---|
| `tag_text_answer` | the user's word on a tag offered by a place of a work's text — the best span of the pieces of a chapter's windows for its name, by its first piece (`passage`) —, bound to the place by the hash of its text: yes, the place is of it but not enough, or wrong — with their closeness then and the cutting it was given on (1 lines, 2 paragraphs, 3 windows, of before, teaching nothing; 4 the spans of the pieces) |

The diagram is made of the migrations by `SchemaDocsTest`: change it with them.

```mermaid
erDiagram
    tag_text_answer {
        BIGINT item_id PK
        BIGINT tag PK
        VARCHAR part_id PK
        INTEGER passage PK
        VARCHAR verdict
        REAL closeness
        TIMESTAMPTZ said_at
        INTEGER cutting
        VARCHAR passage_hash "null"
    }
```
