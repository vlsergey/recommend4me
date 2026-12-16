# The search

How a line typed in the search finds works, and where in a work's text the place it means is. The index of the words
and the search by them are the plugin `plugins/search-lucene` (`SearchProvider`); the search by meaning, the order of
what is found and the place shown are the application's (`app/.../meaning`, `app/.../search`).

## The index of the words

One Lucene index of a content type (`types/<type>/search-index/`, `LuceneIndex`): a document of every item, a field of
every text and value of the item (`SearchDocuments`, `WorkTexts`), its weight in the field's name
(`<marks>.<weight in hundredths>.<key>`). Every text is stemmed once, in its own language (`TextLanguages`,
`Stemmers`), every word at its place — no stop word dropped, a function word may be of a name. A text's language is the
one its work's values say (`SearchField.language`: the description's language of a text, the work's one language of a
chapter — of the index's documents the site's and the user's word, of a card's the model's too, more likely than not as
the list keeps it); of none said, a long text tells its own of its first 1 000 characters, a short one is the
description's.

The documents are brought in by a work of each source over its items (`WorkTexts`, `indexWorkTexts`,
`SiteItemStage.SEARCH_INDEXING`), by the dates of the items' own rows, never by the index of the list (owner, 2026-12-16):
every item whose texts, other data, chapters or values its work is given (`values_at`: the user's word, the dictionaries)
are dated past when its document was written, never written, or written before its type's index was made
(`SearchProvider.madeAt`), has its document made and written again (`SourceCatchUp`) — what is to be written again is told by the dates alone, never by what a document is
made of (owner, 2026-12-09) —, and the index keeps when every document was written (`IndexKept.written`). It knows nothing of the models, nor of the
vectors: no passage and no vector is in it (its format 4).

## The full-text vectors of the windows

What a work is found by by meaning (`FullTextVectors`): of every window of every chapter and of every text searched by
meaning (`TextDef.searchByMeaning`) — a window the encoder cut the text into (`TextEncoder.encodeWindows`,
`windowSpans`), a short text one window, its vector the text's — made as RaBitQ makes its codes (Gao and Long, SIGMOD
2024; Lucene's and Elasticsearch's BBQ): the vector less the centre of its site and kind, turned by the rotation, of
every number whether it is above nought — a bit a number, 128 bytes a window of bge-m3. Kept in the store of the parts of the source
(`PartStore.fullText`, the column family `fullText`, RocksDB's own files of tens of megabytes, not apart from the keys),
of every text one value: the characters of the text and its one full-text vector (`FullTextVectorRepository`); the key of the
centre they were made by kept with the part (`part.full_text`) and with the text's vector (`text_vector.full_text`).

- **Made by the stages that make the windows**, of the windows of the run: the chapters' by the stage of the chapters
  (`PartVectors`, `ChapterEncoding`); a text's — read whole, one window over the whole text, no windows of its own
  (owner, 2026-11-27) — by the stage of the texts (`TextVectors`, `SearchedTexts`), of its vector; of a text whose vector
  is made and whose full-text vector is not, of the vector kept, no model run.
- **The centres and the rotation** (`FullTextCentres`): a constant of every site, not of the user's data (owner,
  2026-12-16: "the site is not added out of nowhere: it is a constant of the SITE"), kept in the configuration its
  plugin carries (`recommend4me/full-text-centres.yaml` among its resources, read with every plugin's by
  `PluginConfiguration`, bound to `FullTextCentreSettings`) — of every encoder of
  windows the mean of the windows of all its chapters encoded and the mean of every one of its texts searched by
  meaning apart (an annotation, a description). Computed outside the
  application by `tools/full-text-centres` of all the vectors of the owner's data, what they were computed of and when
  told in the file, and not touched for a month. A site's chapters and its texts are far apart — the centres of its
  chapters and of its annotations 0.26–0.33, where the sites' own differ by 0.09 (2026-12-16); a site or a text of none
  computed has its vectors turned as they are. The rotation is one random orthogonal matrix of a size, drawn of one seed
  (`FullTextRotation`), the same on every machine, kept nowhere. Centres computed anew come with a version of the application, and so does a new format of the vectors: the
  migration of the sites' files of that version makes every chapter's and text's full-text vectors anew of the windows'
  vectors and the texts' kept, no model run (`V86__full_text_vectors_factored`) — no work of the queue watches for it.
- **One measure of every centre.** A window's score is its closeness to the line as RaBitQ estimates it
  (`FullTextVectors.Closeness`): the line's product with its centre, and the line less the centre with the window's
  signs — twice the sum of the line at the window's bits less the sum of all — times the window's own factor, kept with
  it in half precision: its square length from the centre over the sum of the sizes of its numbers turned. The windows
  of every site and kind of text are held against one another so. One factor of the centre's spread for every window
  erred 12 % more on the pairs nearer than 0.6 (2026-12-16), the windows' lengths from the centre 0.70 ± 0.04.
- **Why these vectors, and why out of Lucene** (owner, 2026-11-25): the windows' vectors in Lucene's graph (HNSW) were float
  vectors of 4 KB, read at random on the disk of the data a step of the graph — minutes a search, and the whole of
  ficbook's 85 million windows 350 GB in the index beside the store's own copy. The full-text vectors are read whole, one file after
  another, what the disk reads well — 11 GB of the whole of ficbook, seconds when the system holds them. Measured on 85
  retellings among 129 250 windows: the window of the answer among the first 1 000 79 times, as by the vectors
  themselves; its chapter among the first 100 70 times, among the first 300 81 — of the vectors themselves 67 and 79.
  Not turned 66 and 78; turned by a Hadamard transform of random signs 67 and 80; not less the centre 63 and 77; of the
  256 leading directions (32 bytes) 59 and 73; of a product quantization of 64 bytes 51 and 72. The line in 4 bits a
  number loses nothing against its numbers whole.

## A search

1. **The line** is read in the interface's language unless written in letters of another (`LineLanguages`); its words,
   stemmed so, without the function words (`Stemmers.stopWords`).
2. **By meaning** (`FullTextNearest`, given the plugin by `SearchContext.nearest`): the line's vector (`TextVectors.query`,
   one short line on the thread of the request), moved by the correction the user's judgments of snippets taught
   (`QueryShift`: q·p + (q·a)(b·p)), less the centre of every site's chapters and of each of its texts, turned, in 4 bits a number — 16 levels evenly from its least to
   its most —, against the full-text vector of every window of the type, read whole: of every bit of the line's levels
   the bits it shares with the window's, counted (`popcount`), made the window's closeness to the line by its centre — the 8 000 windows of the best scores, an item counting with its
   best; its closeness (`MeaningSearch.closeness`, the plugin's) the score on the scale of the line's own nearest.
3. **By words** (`WordSearch`): the words in any of their forms or as beginnings of words, in every field, weighed by the
   field; the whole line in a naming field (title, author) a bonus.
4. **The reranker** (`SearchReranking`): bge-reranker-v2-m3 reads every work found together with the line — a work
   with windows among the first `SearchReranking.WINDOWS` (1 000) of the 8 000 nearest by meaning by those windows,
   each apart, the work's score the best of them (their texts of the store of the parts and the site's own texts,
   `WindowTexts`, no document made, the chapters of every work of a source read by one MultiGet in the order of the
   store's keys); any other work by its document, its title and passage nearest first. The windows are read a portion
   at a time, the nearest first (`SearchReranking.PORTIONS`: the first 100, to 300, to 1 000), the documents with the
   first: every portion but the last a version of the order — the works read by their scores, then the rest as found.
   About 2.7 ms a window on the card; the chapters a window is cut of are read of the disk of the data, a seek a
   chapter, and they are most of the wait (the log tells the two apart). What was read for a line is kept by what it
   was read (`SearchScoreRepository.read_at`): a score read no earlier than the work's document was last written into
   the index (`SearchResult.written`) is the work's as it is, the line searched again reading nothing anew. Measured on
   85 retellings among the 7.5 million windows of 48 966 works (2026-11-25): the work of the scene first 4 times by the
   windows' vectors and 26 by the first 1 000 windows read so; among the first ten 14 and 38 (300 windows: 33; 2 000:
   40; 5 000: 43); a fusion of the two orders by their ranks is worse than the reranker's alone. Qwen3-Embedding-0.6B
   in place of bge-m3, measured alike on 791 134 windows, put the work among the first ten 28 times against bge-m3's 40.
5. **The order** (`SearchWeights`): a weighed sum of the features — the meaning, the words, the line in the name, the
   reranker's score — the weights learnt of the user's judgments, none below half its share; the first of every way of
   finding at the top; of none learnt, the reranker's order.
6. **What is shown** (`Search.matches`): where the words stand together; else the passage nearest by meaning, whole —
   where in it, or around it, the line is said the interface asks apart (below, "The place"). The documents of the
   cards are read once (`SearchDocuments.shown`), the values the list keeps the model gave them among their values —
   no model run —, of their chapters that of the passage nearest alone, every other named; a chapter named is read only
   where the index holds the line's words of the work in its chapters, eight at a time till one has them
   (`WorkSnippet`, `SearchContext.texts`), and for words apart only of a work found by no passage. A snippet the user
   judges is the one the card came with — the passage —, the place shown in it or around it no other snippet.
7. **In versions** (`SearchProgress`, `listItems`): the first page of a search is answered as lines of JSON,
   a version of the page each, written on the thread of the request as a step ends — the works found by words and by
   meaning (2), every portion of the reranker's but the last, and last the page in the order learnt —, each but the
   last with the step at work after it (`PageRefinement`). Its cards are as the index of the list holds them, with what
   the search found in them: what their sites say the interface reads apart. The card of a work is made once a request,
   at the first version that shows it (`ItemList.Paging`). The one who asked gone — another line typed —, the next line
   fails to be sent and the search ends. The interface shows each as it comes (docs/ui.md 11).

## The place

A vector of every piece (token) of a text, so a meaning is found where it is said — a phrase in a long chapter — rather
than by one vector a window is squeezed into (owner, 2026-11-25). Measured on 85 retellings of a work's paragraphs
among 3 002 chapters (128 200 passages): the passage of the answer first 22 times of 85 by the windows' vectors, 29 by
the windows' nearest 300 passages read again by their pieces; among the first ten 40 and 49.

The pieces are made as they are asked for and kept nowhere (owner, 2026-12-15: no index may be larger than the text it
indexes — those of ficbook's chapters, 32 bytes a piece after a projection learnt once, would take five times its
text; "such a computation in a request is OK; search not within the window but in the whole chapter, or say ±5
windows from where it was found"):

- **Asked as the works are shown** (`findSearchPlaces`, `SearchPlaces`), apart from the search: the interface sends the
  line and the works of the page shown with the passage nearest by meaning, their fields and passages as their cards
  came. Of every work the windows of the field from 5 before those of the passage to 5 after them
  (`SearchPlaces.AROUND`), the windows of the page's works read together by the encoder on the card
  (`PieceEncoder.encode`): of every piece bge-m3's ColBERT head (`colbert_linear`, 1024 → 1024, its file beside the
  model's) in the graph, its own 1024 numbers, a piece of a window taken of the window where it stands farthest from an
  edge, so it sees its text on both sides; the line's pieces alike (`PieceEncoder.query`). Of every span of 8 × the
  line's pieces (`PieceSpans.SPAN`), the mean over the line's pieces of the best cosine of a piece of the span
  (MaxSim), the best span the place; shown from the beginning of the word of its first piece to the end of the word of
  its last, the words of the pieces that matched the line's best marked (`PlaceShown`). A computation of the request,
  the owner's word (docs/architecture.md, "What a request computes"): eleven windows of a work, about 30 ms of the
  card.

What is not done by the pieces: finding the candidates, nor their order. The full-text vectors of the windows find
them (above); the centroids of the pieces alone were measured to lose half the answers (owner, 2026-11-25: not to be
tested further).

## What the space costs

Of the ficbook dump (4.7 million chapters, 38 billion characters, about 11 billion pieces, about 85 million windows):
the windows' vectors 2 KB a window of 127 new pieces, about 177 GB — larger than the text, to go too; the windows'
full-text vectors 136 bytes a window with its characters, about 11 GB — what every search reads. The index of the
words: what the texts' words are, no vector. The pieces, which would be 350 GB kept, are made when asked for.

## The tags by a work's own text

The place of a tag in a work's chapters is found as the place of a line searched for — no vector of their own kept:
those of the paragraphs, a second run of the encoder over every chapter, 39 s of the 72 of a turn of 50 works, went
(2026-12-02; `TagPlaces`, `TextTags`):

- **The candidates by the windows**: every name of every tag held against every window of the work's chapters, of a tag
  its three closest windows; the hundred tags closest kept (`ClosestPassages`).
- **The place by the pieces**: the pieces of the names of the tags kept — read as a line is — and of their closest
  windows, of a part those next to each other read at once, both made on the card as the window of the tags is asked,
  as the place of a line searched is (`PieceReading`); the pieces of a run of windows held against every piece of every
  name of the tags read in its part by one product of the matrices (`ClosestSpans`): of a name its best span of 8 × its
  pieces (`PieceSpans`), the mean of the best cosine of every piece of the name, a tag's closeness the best of its
  names'. A span answered on for the tag — by the hash of its text — passed over for the next; an answer's closeness
  read of the pieces of the windows that hold its place.
- **Shown**: the span from the beginning of its first word to the end of its last, the words of the pieces that
  matched best marked (`PlaceShown`), the site's chapter scrolled to its first words.
