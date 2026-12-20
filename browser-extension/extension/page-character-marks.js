/* The character's marks in this work. The dialog keeps its focus and scroll through page redraws. */
(() => {
  window.__recommend4mePage = window.__recommend4mePage || {};
  const r4m = window.__recommend4mePage;
  if (r4m.started) return;
  const { act, api, answeredShown, el, enc, failed, keyOf, nameOf, saving } = r4m;
  let sync = null;

  function characterMarksButton(item, facet, value) {
    const button = el("button", "r4m-button", "✎");
    button.type = "button";
    button.title = t("value.characterMarks", { name: nameOf(value) });
    button.setAttribute("aria-label", button.title);
    button.setAttribute("aria-haspopup", "dialog");
    button.addEventListener("click", (e) => {
      e.preventDefault();
      e.stopPropagation();
      openMarks(item, facet, value, button.title);
    });
    return button;
  }

  function openMarks(item, facet, value, title) {
    const work = keyOf(item);
    const character = value.ref.character;
    const dialog = el("dialog", "r4m-character-marks");
    dialog.setAttribute("aria-label", title);
    dialog.setAttribute("closedby", "any");
    dialog.addEventListener("click", (e) => e.stopPropagation());
    dialog.addEventListener("keydown", (e) => e.stopPropagation());
    const head = el("r4m-dialog-head");
    const close = el("button", "r4m-button", "✕");
    close.type = "button";
    close.setAttribute("aria-label", t("byText.close"));
    close.addEventListener("click", () => dialog.close());
    head.append(el("strong", null, title), close);
    const note = el("div", "r4m-mark-note", t("value.markConfirms"));
    const list = el("r4m-dialog-body", "r4m-mark-options");
    dialog.append(head, note, list);
    const options = [];
    const update = () => {
      const current = r4m.view?.item;
      const field = current?.facets?.find((f) => f.facet === facet);
      const shown = field?.values?.find((v) => v.ref?.kind === "character" && v.ref.character === character);
      if (!shown || field.editable === false || keyOf(current) !== work) {
        dialog.close();
        return;
      }
      note.hidden = shown.corrected === "ADDED" || shown.corrected === "CONFIRMED";
      const has = new Set((shown.marks ?? []).filter((m) => m.character === character).map((m) => m.mark));
      for (const { button, error, mark, on } of options) {
        button.setAttribute("aria-pressed", String(has.has(mark)));
        button.disabled = saving.has(on);
        button.classList.toggle("r4m-saving", button.disabled);
        error.textContent = failed.has(on) ? t("common.failed", { error: failed.get(on) }) : "";
      }
    };
    sync = update;
    dialog.addEventListener("close", () => {
      if (sync === update) sync = null;
      dialog.remove();
    });
    document.body.appendChild(dialog);
    dialog.showModal();
    const traits = { sex: ["male", "female"], role: ["alpha", "beta", "omega"] };
    for (const [kind, choices] of Object.entries(traits)) {
      list.append(el("strong", null, t(`trait.${kind}`)));
      for (const mark of choices) {
        const name = t(`trait.${mark}`);
        const on = `mark|${work}|${facet}|${character}|${mark}`;
        const button = el("button", "r4m-button", name);
        button.type = "button";
        const error = el("r4m-failure");
        error.setAttribute("role", "alert");
        button.addEventListener("click", () => {
          /** @type {Api["CharacterMarkRequest"]} */
          const body = { facet, character, mark, marked: button.getAttribute("aria-pressed") !== "true" };
          const s = item.summary;
          act(
            () => api("PUT", `/api/items/${enc(s.source)}/${enc(s.item)}/corrections/marks`, body),
            (current, answer) => {
              if (keyOf(current) === work) answeredShown(value)(current, answer);
            },
            on,
          );
        });
        options.push({ button, error, mark, on });
        list.append(button, error);
      }
    }
    update();
  }

  Object.assign(r4m, { characterMarksButton, syncCharacterMarks: () => sync?.() });
})();
