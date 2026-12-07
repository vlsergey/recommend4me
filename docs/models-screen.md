# The screen of the models: the design

The screen of the models (`/models/<type>`, `frontend/src/model/ModelsScreen.tsx`) shows every model the application
fits by itself, how it was last fitted, and the buttons to fit it again, compare its methods and choose another. The
first screen was a card per model, 63 of them for the books: six models of the user's answers and 57 models of the
sites' fields (7 sites × 8 fields). The owner sent it back (2026-12-01: "think out a proper interface for the whole
page, from scratch if need be"). This design starts from what the screen is opened for, as `work-screen.md` does.

## 1. The scenarios

| # | Scenario | What it needs |
|---|---|---|
| A | **After marking, has it been learnt?** The user graded or answered a batch and looks whether the models were fitted on it | Of every model at a look: when it was fitted, on how much, whether it is stale or being fitted now |
| B | **A field's offer looked wrong** — Marvel and DC offered to a work of neither — and the user looks for that field's model of that site | The field's model found at once by field and site; how many works it learnt from (a model of 1 work is of no use); its loss beside the same field of the other sites |
| C | **Is another method better?** Compare the methods of a model and make another the main one | The comparison and the choice at every model, alike |
| D | **Fit again, look for the pairs anew, search the settings anew** | The buttons at the model; what runs shown as it runs |
| E | **How good is the model of the grades, and why does it rank as it ranks** | The scale, the grades by step, the quality by every measure, what raises and lowers a work — on asking, not always |

## 2. The inventory

Of every model (`ModelState`): its name and what it is; what it learnt from — the grades, the marks of interest by
interesting and not, the pairs answered by the word, the universes, the queries, a field's works and values —; its
method and the methods it may take (a field of characters: also the way the site's line is read; the fandoms: the way a
site's fandom is read); its quality with its error, and of the fandoms and the search the quality with no learning (one
encoder, one reranker); when it was fitted and how long it took; whether it is stale or being fitted; the settings
chosen and every setting tried; whether a field's settings were searched anew or walked on from the last. Of the model
of the grades besides (`ModelInfo`): the grades by step and where each stands on the scale, the order of the pairs, ρ
and AUC of every parameter tried, the features that raise and lower a work, the encoders missing.

The 57 models of the fields learn with one method today: the method written on each of 57 cards said nothing.

## 3. The layout

**The models of the user's answers** — the grades, interest, the pairs of works, the pairs of authors, the likeness of
the fandoms' names, the search — are rows of one list (`ModelRow`), every one alike, their columns one grid shared by
every row (a subgrid), so a column stands where it stands in every row:

- the status mark (fitted on everything, stale, not fitted, being fitted), the name, what it learnt from, when and how
  long — scenario A;
- the method, a list where there is more than one (`MethodChoice`), its label in its title: the column says what it is;
- the quality, its number with the error written to the digit the error needs (99.91 ± 0.05 %, not 100 ± 0 %), and of a
  share a bar, the error a lighter band, the quality with no learning a mark on it (`modelQuality.tsx`);
- the actions: compare the methods, fit again, look for the pairs anew.

A row pressed unfolds its details under it: what the model is in full, the answers by the word, the notes of its last
fitting, the changes of no word of the user's counted since it was fitted and how many fit it again by themselves
(`AutoChanges`: of the grades and interest one count, of a site's fields one), the settings chosen and tried
(`TriedSettings`); of the model of the grades, its own details (scenario E). Which
rows are unfolded is kept in the browser (`models.open.<id>`). Narrower, the actions go under the row; on a phone,
everything one under another.

**The models of the sites' fields** are one table (`FieldModels`): a row a field, a column a site. A cell is how many
works the model learnt from and its loss on the works held out, small losses with their power of ten (8.1·10⁻⁴); a
model being fitted or never fitted says so. A field's models of every site stand side by side — the losses of one field
are comparable, those of different fields are not, so no cell is coloured by a threshold. Over the table, once: the
methods the models learn with and the ways the line of characters is read, each with how many. A cell pressed opens the
window of its model: when, how long, on how much, its loss, its method and the way of its line, the comparison of the
methods, the settings searched anew, the settings chosen and tried. The table too wide for a phone scrolls in itself,
its first column standing.

The page reads itself again as often as chosen in its heading (`docs/ui.md` 5); an open window shows its model as the
page reads it, a fitting it asked for shown as it goes. A button is busy only with its own press (`docs/ui.md` 3).
