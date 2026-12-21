/*
 * THE EXTENSION'S OWN WORDS, in English, Russian and Serbian (Latin script), shared by the content
 * script (page.js and its parts), the popup, the options page and the userscript for Safari, which the
 * application puts together of these files.
 *
 * The words of a work's tags are in i18n-tags.js, given right after this file: the parts of page.js alone speak them.
 *
 * Keys are flat, "area.purpose", every language the same keys; a word of a count has a key of every
 * plural form, "_one", "_few", "_many", "_other", and is asked with { count }. Params are written
 * {{name}}, as in the server's words (/i18n/<namespace>/<language>.json), which page-application.js
 * reads apart.
 *
 * Declared with var and function, not const: a page may be given the file more than once (a site
 * changing its address without loading a page), and a declaration repeated must not fail.
 */

/** The languages the extension speaks, the first the one it falls back to. */
var R4M_LANGUAGES = ["en", "ru", "sr"];

var R4M_WORDS = {
  en: {
    "app.noAnswer": "The application did not answer",
    "app.silent": "The recommend4me application does not answer",

    "common.pressAgain": "{{what}} — press again to take it back",
    "common.pressAgainAlone": "Press again to take it back",
    "common.failed": "Not saved: {{error}}",

    "panel.saving": "saving…",
    "panel.savingCount": "saving… ({{count}})",
    "panel.open": "open in the application",
    "wholeText.button": "⬇ text {{withText}}/{{parts}}",
    "wholeText.buttonUnknown": "⬇ text",
    "wholeText.buttonWhole": "⬇ text {{withText}}/{{parts}} ✓",
    "wholeText.hint": "{{withText}} of {{parts}} chapters have their text; download the whole text from the site and load it into the application, chapter by chapter",
    "wholeText.hintUnknown": "Download the whole text from the site and load it into the application, chapter by chapter",
    "wholeText.unmatched": "the site's text did not match the chapters of its table of contents: nothing was loaded",
    "panel.unsaved": "The work is not saved yet: it will appear once the page is sent to the application.",
    "panel.prediction": "Prediction",
    "panel.outOf": "out of 10",
    "panel.withoutGrade": "without your grade:",
    "panel.noPrediction": "No prediction yet: the model is not trained yet or the work is not parsed yet",
    "panel.unmeasured": "Too few grades to check the model on works it has not seen: its number is a guess",
    "panel.why": "Why:",
    "fold.close": "Fold: keep only the head on this site",
    "fold.open": "Unfold",
    "unavailable.NOT_FOUND": "Page not found",
    "unavailable.GONE": "Removed from the site",
    "unavailable.HIDDEN": "Access restricted",

    "grade.title": "Grade:",
    "grade.updated": "Updated since grading",
    "grade.previous": "previous version ({{version}}): {{grade}}",
    "interest.title": "Interest:",
    "interest.interesting": "interesting",
    "interest.neutral": "neutral",
    "interest.dull": "not interesting",
    "interest.interestingTitle": "Interesting",
    "interest.neutralTitle": "Neutral",
    "interest.dullTitle": "Not interesting",
    "interest.byModel": "model: interest {{percent}}% (not interesting 0, interesting 100)",
    "facet.laterOffers": "Offered after the work was opened",

    "value.restore": "Bring back: you said the work does not have this",
    "value.removeAdded": "Remove what you added",
    "value.unanswer": "Take your answer back",
    "value.unlikely": "The model thinks the work more likely does not have this",
    "value.confidence": "The model's confidence",
    "value.drafted": "by tag",
    "value.draftedByFandom": "by fandom",
    "value.draftedByFandomFrom": "The universe of the site's fandom «{{from}}»; remove it if the site is wrong",
    "value.implied": "The work has it through a child tag of it; it goes away with that tag",
    "value.draftedFrom": "Filled in by the site's tag «{{from}}» through the universes dictionary; confirm or remove it",
    "value.fromSite": "site",
    "value.fromSiteNote": "The site gives the work this tag; the percentage is the model's word. Confirm or remove it",
    "value.yes": "Yes, the work has this",
    "value.no": "No, the work does not have this",
    "value.mine": "Your answer: the work has this",
    "value.merged": "One character with: {{names}}",
    "value.agent": "AI",
    "value.byAgent": "Answered by {{agent}}: your ✓ or ✕ makes the answer yours",
    "value.markByAgent": "Marked by {{agent}}",
    "value.markMine": "Your mark",
    "value.characterMarks": "Traits of {{name}}",
    "value.markConfirms": "Choosing a trait confirms that the character appears in this work.",
    "trait.sex": "Sex",
    "trait.role": "Omegaverse role",
    "trait.male": "Male",
    "trait.short.male": "m",
    "trait.short.female": "f",
    "trait.female": "Female",
    "trait.alpha": "Alpha",
    "trait.beta": "Beta",
    "trait.omega": "Omega",
    "scale.choose": "The work's rating is {{name}}",
    "scale.chooseAgainstSite": "The work's rating is {{name}} (the site does not allow it)",
    "scale.mine": "your answer",
    "scale.model": "by the model, {{chance}}",
    "scale.none": "unknown",
    "scale.disagree": "The sites disagree: choose yourself",
    "scale.site": "by the site",
    "scale.takeBack": "Take your answer back",
    "value.suggested": "Suggestion",

    "universe.refresh": "Read the universe's Wikidata entries again, and their characters when they are read",

    "candidate.title": "Candidate: {{mentions}}",
    "candidate.more": "Show {{count}} more candidates",
    "candidate.moreByText": "Show more candidates: the {{likeliest}} likeliest and the {{named}} the work's texts name most (3 times at least)",
    "candidate.notMentioned": "not mentioned",
    "candidate.mentions_one": "mentioned {{count}} time",
    "candidate.mentions_few": "mentioned {{count}} times",
    "candidate.mentions_many": "mentioned {{count}} times",
    "candidate.mentions_other": "mentioned {{count}} times",

    "allNamed.universeOthers": "no other universes",
    "allNamed.universeWhat": "universes",
    "allNamed.charactersOthers": "no other main ones",
    "allNamed.charactersWhat": "main characters",
    "allNamed.secondaryOthers": "no other secondary ones",
    "allNamed.secondaryWhat": "secondary characters",
    "allNamed.pairingsOthers": "no other pairings",
    "allNamed.pairingsWhat": "pairings",
    "allNamed.valuesOthers": "no other values",
    "allNamed.valuesWhat": "values",
    "allNamed.doneTitle": "All the work's {{what}} are named: the others are not offered and are rejected for the model. Press to take it back",
    "allNamed.title": "All the work's {{what}} are already named: offer no others and count them as rejected",
    "allNamed.byAgent": "Said by {{agent}}: your ✓ makes it yours, a press of the button takes it back",
    "allNamed.confirmTitle": "Yes, there are no others: make it yours",

    "facet.reached": "Reached: {{values}}",
    "facet.reachedNothing": "This word of the site is bound to nothing: the field does not hold it",
    "facet.find": "Find in this field: {{name}}",
    "facet.findWhere": "Choose the field to look in: {{name}}",
    "facet.silent": "Do not say: {{sites}}",
    "facet.unread": "{{site}}: page not read, only the card is known",
    "facet.confirmAll": "✓ all ({{count}})",
    "facet.confirmAllTitle": "Confirm every value you have not answered on",
    "facet.works": "works: {{count}}",
    "facet.newTag": "new tag, of the catalogue",
    "facet.change": "change: {{what}}",
    "add.fromMain": "now a main character — will become a secondary one",
    "add.fromSecondary": "now a secondary character — will become a main one",
    "facet.chooseHint": "Choose one of the list: only what the dictionary knows can be added here",

    "mark.plus": "{{what}}: a reason to choose the work",
    "mark.minus": "{{what}}: a reason to turn it down",
    "mark.review": "Review",
    "mark.cover": "Cover",
    "mark.picture": "Picture",

    "card.saving": "recommend4me: the work is being saved",
    "card.pending": "recommend4me: the prediction is still being worked out",
    "card.prediction": "recommend4me: the prediction out of 10",
    "card.grade": "Your grade",
    "card.modelInterest": "(model: interest {{percent}}%)",
    "card.notSaved": "recommend4me: the mark is not saved — {{error}}",

    "paging.start": "▶ Page through all",
    "paging.startTitle": "recommend4me: open every next page of the list by itself — each once it is sent to the application and every work on it is saved there, not waiting for the predictions",
    "paging.stop": "⏸ Stop paging",
    "paging.stopWaiting": "⏸ Stop paging · {{what}}",
    "paging.stopTitle": "recommend4me: the list is being paged through; press to stop",
    "paging.sending": "the page is being sent",
    "paging.cards_one": "waiting for {{count}} work",
    "paging.cards_few": "waiting for {{count}} works",
    "paging.cards_many": "waiting for {{count}} works",
    "paging.cards_other": "waiting for {{count}} works",

    "counts.kept": "kept {{count}}",
    "counts.keptTitle": "recommend4me: the site counts {{seen}}, the application keeps {{count}} — open the list to send it anew",

    "popup.tracking": "tracking",
    "popup.checking": "Checking the application…",
    "popup.send": "Send this page now",
    "popup.recent": "Recent pages",
    "popup.options": "Settings",
    "popup.openApp": "Open the application",
    "popup.answers": "The application at {{server}} answers; sources: {{sources}}",
    "popup.noSources": "none",
    "popup.silent": "The application at {{server}} does not answer ({{error}}). Is it running?",
    "popup.nothingSent": "Nothing sent yet",
    "popup.failed": "{{time}} {{url}} — error: {{error}}",
    "popup.unwanted": "{{time}} {{url}} — no source wants it",
    "popup.nothingNew": "nothing new",
    "popup.partTitle": "“{{title}}”",
    "popup.untitled": "an untitled chapter",
    "popup.partText": "text of {{title}}{{of}}: {{length}} characters",

    "options.title": "recommend4me — settings",
    "options.server": "The application's address",
    "options.enabled": "Send the pages (tracking mode)",
    "options.decorate": "Show the prediction, the grade, the tags and the hints on the sites' pages",
    "options.language": "Language",
    "options.languageBrowser": "The browser's",
    "options.save": "Save",
    "options.saved": "Saved",
    "options.privacy": "The extension sends the application only the pages of the sites its sources need — it takes the list of addresses from the application itself. No other page goes anywhere.",
  },

  ru: {
    "app.noAnswer": "Приложение не ответило",
    "app.silent": "Приложение recommend4me не отвечает",

    "common.pressAgain": "{{what}} — нажмите ещё раз, чтобы снять",
    "common.pressAgainAlone": "Нажмите ещё раз, чтобы снять",
    "common.failed": "Не сохранено: {{error}}",

    "panel.saving": "сохраняю…",
    "panel.savingCount": "сохраняю… ({{count}})",
    "panel.open": "открыть в приложении",
    "wholeText.button": "⬇ текст {{withText}}/{{parts}}",
    "wholeText.buttonUnknown": "⬇ текст",
    "wholeText.buttonWhole": "⬇ текст {{withText}}/{{parts}} ✓",
    "wholeText.hint": "{{withText}} из {{parts}} глав с текстом; скачать весь текст с сайта и загрузить его в приложение по главам",
    "wholeText.hintUnknown": "Скачать весь текст с сайта и загрузить его в приложение по главам",
    "wholeText.unmatched": "текст с сайта не совпал с главами его оглавления: ничего не загружено",
    "panel.unsaved": "Работа ещё не сохранена: она появится, когда страница будет отправлена приложению.",
    "panel.prediction": "Прогноз",
    "panel.outOf": "из 10",
    "panel.withoutGrade": "без вашей оценки:",
    "panel.noPrediction": "Прогноза пока нет: модель ещё не обучена или работа ещё не разобрана",
    "panel.unmeasured": "Оценок слишком мало, чтобы проверить модель на работах, которых она не видела: её число — догадка",
    "panel.why": "Почему:",
    "fold.close": "Свернуть: на этом сайте останется только заголовок",
    "fold.open": "Развернуть",
    "unavailable.NOT_FOUND": "Страница не найдена",
    "unavailable.GONE": "Удалено с сайта",
    "unavailable.HIDDEN": "Доступ ограничен",

    "grade.title": "Оценка:",
    "grade.updated": "Обновлено после оценки",
    "grade.previous": "прошлая версия ({{version}}): {{grade}}",
    "interest.title": "Интерес:",
    "interest.interesting": "интересно",
    "interest.neutral": "нейтрально",
    "interest.dull": "неинтересно",
    "interest.interestingTitle": "Интересно",
    "interest.neutralTitle": "Нейтрально",
    "interest.dullTitle": "Неинтересно",
    "interest.byModel": "модель: интерес {{percent}}% («неинтересно» 0, «интересно» 100)",
    "facet.laterOffers": "Предложено уже после открытия работы",

    "value.restore": "Вернуть: вы сказали, что этого у работы нет",
    "value.removeAdded": "Убрать добавленное вами",
    "value.unanswer": "Снять ваш ответ",
    "value.unlikely": "Модель считает, что скорее этого у работы нет",
    "value.confidence": "Уверенность модели",
    "value.drafted": "по тегу",
    "value.draftedByFandom": "по фандому",
    "value.draftedByFandomFrom": "Вселенная фандома сайта «{{from}}»; уберите, если сайт ошибся",
    "value.implied": "Есть у работы через свой подтег; уйдёт вместе с ним",
    "value.draftedFrom": "Заполнено по тегу сайта «{{from}}» через словарь вселенных; подтвердите или уберите",
    "value.fromSite": "сайт",
    "value.fromSiteNote": "Этот тег работе даёт сайт; процент — мнение модели. Подтвердите или уберите",
    "value.yes": "Да, это у работы есть",
    "value.no": "Нет, этого у работы нет",
    "value.mine": "Ваш ответ: это у работы есть",
    "value.merged": "Один персонаж с: {{names}}",
    "value.agent": "ИИ",
    "value.byAgent": "Ответил {{agent}}: ваши ✓ или ✕ делают ответ вашим",
    "value.markByAgent": "Отметил {{agent}}",
    "value.markMine": "Ваша отметка",
    "value.characterMarks": "Характеристики персонажа «{{name}}»",
    "value.markConfirms": "Выбор характеристики подтвердит, что персонаж есть в произведении.",
    "trait.sex": "Пол",
    "trait.role": "Роль в омегаверсе",
    "trait.male": "Мужской",
    "trait.short.male": "муж",
    "trait.short.female": "жен",
    "trait.female": "Женский",
    "trait.alpha": "Альфа",
    "trait.beta": "Бета",
    "trait.omega": "Омега",
    "scale.choose": "Рейтинг работы — {{name}}",
    "scale.chooseAgainstSite": "Рейтинг работы — {{name}} (сайт такого не допускает)",
    "scale.mine": "ваш ответ",
    "scale.model": "по модели, {{chance}}",
    "scale.none": "не определён",
    "scale.disagree": "Сайты расходятся: выберите сами",
    "scale.site": "по сайту",
    "scale.takeBack": "Снять ваш ответ",
    "value.suggested": "Подсказка",

    "universe.refresh": "Заново спросить у Викиданных записи вселенной — и персонажей, если они загружаются",

    "candidate.title": "Кандидат: {{mentions}}",
    "candidate.more": "Показать ещё {{count}} кандидатов",
    "candidate.moreByText": "Показать ещё кандидатов: {{likeliest}} самых вероятных и {{named}} чаще всего упомянутых в текстах работы (не меньше 3 раз)",
    "candidate.notMentioned": "не упоминается",
    "candidate.mentions_one": "упоминается {{count}} раз",
    "candidate.mentions_few": "упоминается {{count}} раза",
    "candidate.mentions_many": "упоминается {{count}} раз",
    "candidate.mentions_other": "упоминается {{count}} раза",

    "allNamed.universeOthers": "других вселенных нет",
    "allNamed.universeWhat": "вселенные",
    "allNamed.charactersOthers": "других главных нет",
    "allNamed.charactersWhat": "главные персонажи",
    "allNamed.secondaryOthers": "других второстепенных нет",
    "allNamed.secondaryWhat": "второстепенные персонажи",
    "allNamed.pairingsOthers": "других пэйрингов нет",
    "allNamed.pairingsWhat": "пэйринги",
    "allNamed.valuesOthers": "других значений нет",
    "allNamed.valuesWhat": "значения",
    "allNamed.doneTitle": "Названы все {{what}} работы: остальные не предлагаются и для модели отклонены. Нажмите, чтобы снять",
    "allNamed.title": "Все {{what}} работы уже названы: остальные не предлагать и считать отклонёнными",
    "allNamed.byAgent": "Отметил {{agent}}: ваша ✓ делает отметку вашей, нажатие на кнопку снимает её",
    "allNamed.confirmTitle": "Да, других нет: сделать отметку вашей",

    "facet.reached": "Дошло до: {{values}}",
    "facet.reachedNothing": "Это слово сайта ни к чему не привязано: в поле его нет",
    "facet.find": "Найти в этом поле: {{name}}",
    "facet.findWhere": "Выбрать, в каком поле искать: {{name}}",
    "facet.silent": "Не указывают: {{sites}}",
    "facet.unread": "{{site}}: страница не прочитана, известна только карточка",
    "facet.confirmAll": "✓ все ({{count}})",
    "facet.confirmAllTitle": "Подтвердить все значения без вашего ответа",
    "facet.works": "работ: {{count}}",
    "facet.newTag": "новый тег, из каталога",
    "facet.change": "сменить: {{what}}",
    "add.fromMain": "сейчас среди главных — перейдёт во второстепенные",
    "add.fromSecondary": "сейчас среди второстепенных — перейдёт в главные",
    "facet.chooseHint": "Выберите из списка: сюда можно добавить только то, что есть в словаре",

    "mark.plus": "{{what}}: повод выбрать работу",
    "mark.minus": "{{what}}: повод отказаться от неё",
    "mark.review": "Отзыв",
    "mark.cover": "Обложка",
    "mark.picture": "Картинка",

    "card.saving": "recommend4me: работа сохраняется",
    "card.pending": "recommend4me: прогноз ещё считается",
    "card.prediction": "recommend4me: прогноз из 10",
    "card.grade": "Ваша оценка",
    "card.modelInterest": "(модель: интерес {{percent}}%)",
    "card.notSaved": "recommend4me: отметка не сохранена — {{error}}",

    "paging.start": "▶ Листать все страницы",
    "paging.startTitle": "recommend4me: самому открывать следующие страницы списка — каждую, когда она отправлена в приложение и все работы на ней в нём записаны, не дожидаясь прогнозов",
    "paging.stop": "⏸ Остановить листание",
    "paging.stopWaiting": "⏸ Остановить листание · {{what}}",
    "paging.stopTitle": "recommend4me: список листается; нажмите, чтобы остановить",
    "paging.sending": "страница отправляется",
    "paging.cards_one": "ждём {{count}} работу",
    "paging.cards_few": "ждём {{count}} работы",
    "paging.cards_many": "ждём {{count}} работ",
    "paging.cards_other": "ждём {{count}} работы",

    "counts.kept": "в базе {{count}}",
    "counts.keptTitle": "recommend4me: на сайте {{seen}}, в приложении {{count}} — откройте список, чтобы отправить его заново",

    "popup.tracking": "слежение",
    "popup.checking": "Проверяю приложение…",
    "popup.send": "Отправить эту страницу сейчас",
    "popup.recent": "Последние страницы",
    "popup.options": "Настройки",
    "popup.openApp": "Открыть приложение",
    "popup.answers": "Приложение на {{server}} отвечает; источники: {{sources}}",
    "popup.noSources": "нет",
    "popup.silent": "Приложение на {{server}} не отвечает ({{error}}). Запущено ли оно?",
    "popup.nothingSent": "Пока ничего не отправлено",
    "popup.failed": "{{time}} {{url}} — ошибка: {{error}}",
    "popup.unwanted": "{{time}} {{url}} — ни одному источнику не нужна",
    "popup.nothingNew": "ничего нового",
    "popup.partTitle": "«{{title}}»",
    "popup.untitled": "главы без названия",
    "popup.partText": "текст {{title}}{{of}}: {{length}} знаков",

    "options.title": "recommend4me — настройки",
    "options.server": "Адрес приложения",
    "options.enabled": "Отправлять страницы (режим слежения)",
    "options.decorate": "Показывать на страницах сайтов прогноз, оценку, теги и подсказки",
    "options.language": "Язык",
    "options.languageBrowser": "Как в браузере",
    "options.save": "Сохранить",
    "options.saved": "Сохранено",
    "options.privacy": "Расширение отправляет приложению только страницы тех сайтов, которые нужны его источникам — список адресов оно берёт у самого приложения. Другие страницы никуда не уходят.",
  },

  sr: {
    "app.noAnswer": "Aplikacija nije odgovorila",
    "app.silent": "Aplikacija recommend4me ne odgovara",

    "common.pressAgain": "{{what}} — pritisnite ponovo da poništite",
    "common.pressAgainAlone": "Pritisnite ponovo da poništite",
    "common.failed": "Nije sačuvano: {{error}}",

    "panel.saving": "čuvam…",
    "panel.savingCount": "čuvam… ({{count}})",
    "panel.open": "otvori u aplikaciji",
    "wholeText.button": "⬇ tekst {{withText}}/{{parts}}",
    "wholeText.buttonUnknown": "⬇ tekst",
    "wholeText.buttonWhole": "⬇ tekst {{withText}}/{{parts}} ✓",
    "wholeText.hint": "{{withText}} od {{parts}} poglavlja ima tekst; preuzmi ceo tekst sa sajta i učitaj ga u aplikaciju po poglavljima",
    "wholeText.hintUnknown": "Preuzmi ceo tekst sa sajta i učitaj ga u aplikaciju po poglavljima",
    "wholeText.unmatched": "tekst sa sajta se nije poklopio sa poglavljima njegovog sadržaja: ništa nije učitano",
    "panel.unsaved": "Delo još nije sačuvano: pojaviće se kada stranica bude poslata aplikaciji.",
    "panel.prediction": "Predviđanje",
    "panel.outOf": "od 10",
    "panel.withoutGrade": "bez vaše ocene:",
    "panel.noPrediction": "Predviđanja još nema: model još nije obučen ili delo još nije raščlanjeno",
    "panel.unmeasured": "Premalo ocena da se model proveri na delima koja nije video: njegov broj je nagađanje",
    "panel.why": "Zašto:",
    "fold.close": "Skupi: na ovom sajtu ostaje samo naslov",
    "fold.open": "Raširi",
    "unavailable.NOT_FOUND": "Stranica nije pronađena",
    "unavailable.GONE": "Uklonjeno sa sajta",
    "unavailable.HIDDEN": "Pristup ograničen",

    "grade.title": "Ocena:",
    "grade.updated": "Ažurirano posle ocene",
    "grade.previous": "prethodna verzija ({{version}}): {{grade}}",
    "interest.title": "Interesovanje:",
    "interest.interesting": "zanimljivo",
    "interest.neutral": "neutralno",
    "interest.dull": "nezanimljivo",
    "interest.interestingTitle": "Zanimljivo",
    "interest.neutralTitle": "Neutralno",
    "interest.dullTitle": "Nezanimljivo",
    "interest.byModel": "model: interesovanje {{percent}}% (nezanimljivo 0, zanimljivo 100)",
    "facet.laterOffers": "Predloženo pošto je delo otvoreno",

    "value.restore": "Vrati: rekli ste da delo ovo nema",
    "value.removeAdded": "Uklonite ono što ste dodali",
    "value.unanswer": "Poništite svoj odgovor",
    "value.unlikely": "Model smatra da delo ovo verovatnije nema",
    "value.confidence": "Pouzdanost modela",
    "value.drafted": "po tagu",
    "value.draftedByFandom": "po fandomu",
    "value.draftedByFandomFrom": "Univerzum fandoma sajta „{{from}}“; uklonite ako sajt greši",
    "value.implied": "Delo ga ima preko njegovog podređenog taga; nestaje zajedno s njim",
    "value.draftedFrom": "Popunjeno po tagu sajta „{{from}}“ preko rečnika univerzuma; potvrdite ili uklonite",
    "value.fromSite": "sajt",
    "value.fromSiteNote": "Ovaj tag delu daje sajt; procenat je mišljenje modela. Potvrdite ili uklonite",
    "value.yes": "Da, delo ovo ima",
    "value.no": "Ne, delo ovo nema",
    "value.mine": "Vaš odgovor: delo ovo ima",
    "value.merged": "Jedan lik sa: {{names}}",
    "value.agent": "VI",
    "value.byAgent": "Odgovorio {{agent}}: vaše ✓ ili ✕ čini odgovor vašim",
    "value.markByAgent": "Označio {{agent}}",
    "value.markMine": "Vaša oznaka",
    "value.characterMarks": "Osobine lika „{{name}}“",
    "value.markConfirms": "Izbor osobine potvrđuje da se lik pojavljuje u ovom delu.",
    "trait.sex": "Pol",
    "trait.role": "Uloga u omegaversu",
    "trait.male": "Muški",
    "trait.short.male": "muš",
    "trait.short.female": "žen",
    "trait.female": "Ženski",
    "trait.alpha": "Alfa",
    "trait.beta": "Beta",
    "trait.omega": "Omega",
    "scale.choose": "Rejting dela je {{name}}",
    "scale.chooseAgainstSite": "Rejting dela je {{name}} (sajt to ne dozvoljava)",
    "scale.mine": "vaš odgovor",
    "scale.model": "po modelu, {{chance}}",
    "scale.none": "nepoznat",
    "scale.disagree": "Sajtovi se ne slažu: izaberite sami",
    "scale.site": "po sajtu",
    "scale.takeBack": "Povuci vaš odgovor",
    "value.suggested": "Savet",

    "universe.refresh": "Ponovo pitaj Vikipodatke za unose univerzuma — i likove, kad se učitavaju",

    "candidate.title": "Kandidat: {{mentions}}",
    "candidate.more": "Prikaži još {{count}} kandidata",
    "candidate.moreByText": "Prikaži još kandidata: {{likeliest}} najverovatnija i {{named}} najčešće pomenuta u tekstovima dela (bar 3 puta)",
    "candidate.notMentioned": "ne pominje se",
    "candidate.mentions_one": "pominje se {{count}} put",
    "candidate.mentions_few": "pominje se {{count}} puta",
    "candidate.mentions_many": "pominje se {{count}} puta",
    "candidate.mentions_other": "pominje se {{count}} puta",

    "allNamed.universeOthers": "nema drugih univerzuma",
    "allNamed.universeWhat": "univerzumi",
    "allNamed.charactersOthers": "nema drugih glavnih",
    "allNamed.charactersWhat": "glavni likovi",
    "allNamed.secondaryOthers": "nema drugih sporednih",
    "allNamed.secondaryWhat": "sporedni likovi",
    "allNamed.pairingsOthers": "nema drugih parova",
    "allNamed.pairingsWhat": "parovi",
    "allNamed.valuesOthers": "drugih vrednosti nema",
    "allNamed.valuesWhat": "vrednosti",
    "allNamed.doneTitle": "Navedeni su svi {{what}} dela: ostali se ne nude i za model su odbijeni. Pritisnite da poništite",
    "allNamed.title": "Svi {{what}} dela su već navedeni: ostale ne nuditi i smatrati odbijenim",
    "allNamed.byAgent": "Označio {{agent}}: vaša ✓ čini oznaku vašom, pritisak na dugme je uklanja",
    "allNamed.confirmTitle": "Da, drugih nema: učinite oznaku vašom",

    "facet.reached": "Stiglo do: {{values}}",
    "facet.reachedNothing": "Ova reč sajta nije ni za šta vezana: polje je nema",
    "facet.find": "Pronađi u ovom polju: {{name}}",
    "facet.findWhere": "Izaberi polje za pretragu: {{name}}",
    "facet.silent": "Ne navode: {{sites}}",
    "facet.unread": "{{site}}: stranica nije pročitana, poznata je samo kartica",
    "facet.confirmAll": "✓ sve ({{count}})",
    "facet.confirmAllTitle": "Potvrdi sve vrednosti bez vašeg odgovora",
    "facet.works": "dela: {{count}}",
    "facet.newTag": "novi tag, iz kataloga",
    "facet.change": "promeni: {{what}}",
    "add.fromMain": "sada među glavnim likovima — prelazi u sporedne",
    "add.fromSecondary": "sada među sporednim likovima — prelazi u glavne",
    "facet.chooseHint": "Izaberite sa liste: ovde se može dodati samo ono što rečnik poznaje",

    "mark.plus": "{{what}}: razlog da se delo izabere",
    "mark.minus": "{{what}}: razlog da se od njega odustane",
    "mark.review": "Recenzija",
    "mark.cover": "Korica",
    "mark.picture": "Slika",

    "card.saving": "recommend4me: delo se čuva",
    "card.pending": "recommend4me: predviđanje se još računa",
    "card.prediction": "recommend4me: predviđanje od 10",
    "card.grade": "Vaša ocena",
    "card.modelInterest": "(model: interesovanje {{percent}}%)",
    "card.notSaved": "recommend4me: oznaka nije sačuvana — {{error}}",

    "paging.start": "▶ Listaj sve strane",
    "paging.startTitle": "recommend4me: sam otvarati sledeće strane spiska — svaku kad je poslata aplikaciji i sva dela na njoj su u njoj zapisana, ne čekajući predviđanja",
    "paging.stop": "⏸ Zaustavi listanje",
    "paging.stopWaiting": "⏸ Zaustavi listanje · {{what}}",
    "paging.stopTitle": "recommend4me: spisak se lista; pritisnite da zaustavite",
    "paging.sending": "strana se šalje",
    "paging.cards_one": "čeka se {{count}} delo",
    "paging.cards_few": "čekaju se {{count}} dela",
    "paging.cards_many": "čeka se {{count}} dela",
    "paging.cards_other": "čeka se {{count}} dela",

    "counts.kept": "u bazi {{count}}",
    "counts.keptTitle": "recommend4me: na sajtu {{seen}}, u aplikaciji {{count}} — otvorite spisak da biste ga ponovo poslali",

    "popup.tracking": "praćenje",
    "popup.checking": "Proveravam aplikaciju…",
    "popup.send": "Pošalji ovu stranicu sada",
    "popup.recent": "Poslednje stranice",
    "popup.options": "Podešavanja",
    "popup.openApp": "Otvori aplikaciju",
    "popup.answers": "Aplikacija na {{server}} odgovara; izvori: {{sources}}",
    "popup.noSources": "nema",
    "popup.silent": "Aplikacija na {{server}} ne odgovara ({{error}}). Da li je pokrenuta?",
    "popup.nothingSent": "Još ništa nije poslato",
    "popup.failed": "{{time}} {{url}} — greška: {{error}}",
    "popup.unwanted": "{{time}} {{url}} — nijednom izvoru nije potrebna",
    "popup.nothingNew": "ništa novo",
    "popup.partTitle": "„{{title}}“",
    "popup.untitled": "poglavlja bez naslova",
    "popup.partText": "tekst {{title}}{{of}}: {{length}} znakova",

    "options.title": "recommend4me — podešavanja",
    "options.server": "Adresa aplikacije",
    "options.enabled": "Šalji stranice (režim praćenja)",
    "options.decorate": "Prikazuj predviđanje, ocenu, tagove i savete na stranicama sajtova",
    "options.language": "Jezik",
    "options.languageBrowser": "Kao u pregledaču",
    "options.save": "Sačuvaj",
    "options.saved": "Sačuvano",
    "options.privacy": "Proširenje šalje aplikaciji samo stranice onih sajtova koji su potrebni njenim izvorima — spisak adresa uzima od same aplikacije. Ostale stranice ne idu nikuda.",
  },
};

/** The first of the browser's languages the extension speaks ("sr-Latn-RS" is "sr"), else English. */
function browserLanguage() {
  const wanted = (navigator.languages?.length ? navigator.languages : [navigator.language || ""])
    .map((tag) => String(tag).split("-")[0].toLowerCase());
  return wanted.find((language) => R4M_LANGUAGES.includes(language)) || R4M_LANGUAGES[0];
}

/** The language spoken: the one chosen in the options, else the browser's. */
var r4mLanguage = browserLanguage();

/** Speaks [chosen] — one of R4M_LANGUAGES; anything else ("" — not chosen) is the browser's language. */
// biome-ignore lint/correctness/noUnusedVariables: called by page-application.js, popup.js and options.js, loaded after this file
function setLanguage(chosen) {
  r4mLanguage = R4M_LANGUAGES.includes(chosen) ? chosen : browserLanguage();
}

/** The language spoken, as Intl takes it: numbers, times and plural forms. Serbian in its Latin script. */
function r4mLocale() {
  return r4mLanguage === "sr" ? "sr-Latn" : r4mLanguage;
}

/** [text] with every {{name}} filled from [params]; a param not given stays as it is written. */
function fill(text, params) {
  return String(text).replace(/\{\{(\w+)\}\}/g, (all, name) => (params && params[name] !== undefined && params[name] !== null ? String(params[name]) : all));
}

/**
 * The extension's words of [key] in the language spoken, filled from [params]; with params.count, of
 * the plural form of that count ("<key>_one", "<key>_few"…). A key missing is shown as it is.
 */
function t(key, params) {
  const words = R4M_WORDS[r4mLanguage] || R4M_WORDS.en;
  let at = key;
  if (params && typeof params.count === "number" && words[key] === undefined) {
    at = `${key}_${new Intl.PluralRules(r4mLocale()).select(params.count)}`;
    if (words[at] === undefined) at = `${key}_other`;
  }
  return fill(words[at] !== undefined ? words[at] : key, params);
}

/**
 * Joins [more] — { language: { key: word } } — to the words of every language: the words of one area kept in a file of
 * their own (i18n-tags.js), given after this one. Given again, the same words are put in again.
 */
// biome-ignore lint/correctness/noUnusedVariables: called by i18n-tags.js, loaded after this file
function r4mAddWords(more) {
  Object.entries(more).forEach(([language, words]) => {
    Object.assign(R4M_WORDS[language], words);
  });
}

/** The words of an extension's page put in: the text of every [data-i18n] element, its key the attribute's value. */
// biome-ignore lint/correctness/noUnusedVariables: called by popup.js and options.js, loaded after this file
function translatePage() {
  document.documentElement.lang = r4mLanguage;
  document.querySelectorAll("[data-i18n]").forEach((e) => {
    e.textContent = t(e.getAttribute("data-i18n"));
  });
}
