# The events and the works of the application

Made of the compiled code by `EventFlowDocsTest` (`gradlew :app:test --tests "*EventFlowDocsTest*"`): a change
of the code that changes what leads to what fails the test, and the test writes this file anew — commit it.
What it reads is said in `EventFlow`: an event is an object of a class some `@EventListener` listens to; a work
is planned by `Tasks.plan` or run by `Tasks.run`, its kind named where it is planned.

An arrow is "may lead to, directly": the events a thing makes, the works it plans. A request's events and
works go on as the diagram shows.

## Legend

```mermaid
flowchart LR
    outside(("from outside: the start, a loop of the background")) --> event["an event of the application"]
    event --> task{{"a task of the queue, by its kind"}}
    task --> event
```

- a circle: what comes from outside the flow — `start`, the start of the application (the listeners of
  `ApplicationReadyEvent`) deciding of the data; `left by the last run`, the works the last run left in the
  queue planned again by their owners (`Tasks.resume`); a loop of the background by its name
  (`Background.start`, `every`, `endless`);
- a box: an event of the application, by its class;
- a hexagon: a task of the queue, by its `TaskKind`;
- a request of the interface or the extension: a row of the table below, by its operation's id.

## What leads to what

```mermaid
flowchart LR

    o_background(("background"))
    o_job__(("job-*"))
    o_pictures(("pictures"))
    o_reparse(("reparse"))
    o_stage_run(("stage-run"))
    o_start(("start"))
    o_tags_above(("tags-above"))
    o_universes_languages(("universes-languages"))
    e_AuthorMannerChangeEvent["AuthorMannerChangeEvent"]
    e_CharacterRelationChangeEvent["CharacterRelationChangeEvent"]
    e_FandomRelationChangeEvent["FandomRelationChangeEvent"]
    e_FandomVectorChangeEvent["FandomVectorChangeEvent"]
    e_FieldModelFitEvent["FieldModelFitEvent"]
    e_FullTextCentreFitEvent["FullTextCentreFitEvent"]
    e_PieceProjectionFitEvent["PieceProjectionFitEvent"]
    e_RatedWorkValueFillEvent["RatedWorkValueFillEvent"]
    e_SearchJudgmentEvent["SearchJudgmentEvent"]
    e_SiteFandomBindingChangeEvent["SiteFandomBindingChangeEvent"]
    e_SiteFandomParentChangeEvent["SiteFandomParentChangeEvent"]
    e_SiteFandomSynonymChangeEvent["SiteFandomSynonymChangeEvent"]
    e_SiteItemCastEncodeEvent["SiteItemCastEncodeEvent"]
    e_SiteItemChapterChangeEvent["SiteItemChapterChangeEvent"]
    e_SiteItemMarkChangeEvent["SiteItemMarkChangeEvent"]
    e_SiteItemPictureAnalysisEvent["SiteItemPictureAnalysisEvent"]
    e_SiteItemPictureDownloadEvent["SiteItemPictureDownloadEvent"]
    e_SiteItemPictureListEvent["SiteItemPictureListEvent"]
    e_SiteItemRemoveEvent["SiteItemRemoveEvent"]
    e_SiteItemSetVectorChangeEvent["SiteItemSetVectorChangeEvent"]
    e_SiteItemTextVectorChangeEvent["SiteItemTextVectorChangeEvent"]
    e_SiteItemWriteEvent["SiteItemWriteEvent"]
    e_SiteSeriesPageChangeEvent["SiteSeriesPageChangeEvent"]
    e_SiteStoreOpenEvent["SiteStoreOpenEvent"]
    e_SiteTagBindingChangeEvent["SiteTagBindingChangeEvent"]
    e_SiteTagParentChangeEvent["SiteTagParentChangeEvent"]
    e_SiteTagSynonymChangeEvent["SiteTagSynonymChangeEvent"]
    e_TagChangeEvent["TagChangeEvent"]
    e_TagTextAnswerEvent["TagTextAnswerEvent"]
    e_TypeStoreOpenEvent["TypeStoreOpenEvent"]
    e_UniverseChangeEvent["UniverseChangeEvent"]
    e_WorkCastNameFillEvent["WorkCastNameFillEvent"]
    e_WorkChangeEvent["WorkChangeEvent"]
    e_WorkDocumentWriteEvent["WorkDocumentWriteEvent"]
    e_WorkFieldChangeEvent["WorkFieldChangeEvent"]
    e_WorkFieldFillEvent["WorkFieldFillEvent"]
    e_WorkGradeChangeEvent["WorkGradeChangeEvent"]
    e_WorkGroupChangeEvent["WorkGroupChangeEvent"]
    e_WorkInterestChangeEvent["WorkInterestChangeEvent"]
    e_WorkMannerChangeEvent["WorkMannerChangeEvent"]
    e_WorkMannerFillEvent["WorkMannerFillEvent"]
    e_WorkRelationChangeEvent["WorkRelationChangeEvent"]
    e_WorkSeriesChangeEvent["WorkSeriesChangeEvent"]
    e_WorkSetVectorFillEvent["WorkSetVectorFillEvent"]
    e_WorkTextVectorFillEvent["WorkTextVectorFillEvent"]
    w_analyseSiteItemPictures{{"analyseSiteItemPictures"}}
    w_applyDictionaryChanges{{"applyDictionaryChanges"}}
    w_compareAuthorPairMethods{{"compareAuthorPairMethods"}}
    w_compareFandomWays{{"compareFandomWays"}}
    w_compareFieldMethods{{"compareFieldMethods"}}
    w_compareGradeScorers{{"compareGradeScorers"}}
    w_compareInterestScorers{{"compareInterestScorers"}}
    w_comparePairMethods{{"comparePairMethods"}}
    w_countFandomWorks{{"countFandomWorks"}}
    w_countTags{{"countTags"}}
    w_dropOtherEncoderVectors{{"dropOtherEncoderVectors"}}
    w_encodeFandomNames{{"encodeFandomNames"}}
    w_encodeSiteItemCasts{{"encodeSiteItemCasts"}}
    w_encodeSiteItemChapters{{"encodeSiteItemChapters"}}
    w_encodeSiteItemTexts{{"encodeSiteItemTexts"}}
    w_encodeTagNames{{"encodeTagNames"}}
    w_eraseDifferentInSeries{{"eraseDifferentInSeries"}}
    w_fillWorkFields{{"fillWorkFields"}}
    w_fitDuplicateModel{{"fitDuplicateModel"}}
    w_fitFandomLikeness{{"fitFandomLikeness"}}
    w_fitFieldModels{{"fitFieldModels"}}
    w_fitFullTextCentre{{"fitFullTextCentre"}}
    w_fitGradeModels{{"fitGradeModels"}}
    w_fitHeldOutModel{{"fitHeldOutModel"}}
    w_fitPieceProjection{{"fitPieceProjection"}}
    w_fitSearchWeights{{"fitSearchWeights"}}
    w_fitSetDirections{{"fitSetDirections"}}
    w_fitTagTextModel{{"fitTagTextModel"}}
    w_indexWorkTexts{{"indexWorkTexts"}}
    w_keepOutWorks{{"keepOutWorks"}}
    w_keyNamedValues{{"keyNamedValues"}}
    w_letGoUnusedFandoms{{"letGoUnusedFandoms"}}
    w_makeAuthorManners{{"makeAuthorManners"}}
    w_makeLanguageTops{{"makeLanguageTops"}}
    w_makeSeriesManners{{"makeSeriesManners"}}
    w_makeSiteItemSetVectors{{"makeSiteItemSetVectors"}}
    w_makeWorkManners{{"makeWorkManners"}}
    w_measurePartWorth{{"measurePartWorth"}}
    w_measureWorkSizes{{"measureWorkSizes"}}
    w_nameFandoms{{"nameFandoms"}}
    w_nameTags{{"nameTags"}}
    w_predictWorks{{"predictWorks"}}
    w_readScorerInput{{"readScorerInput"}}
    w_relateTagsBySites{{"relateTagsBySites"}}
    w_relistChangedWorks{{"relistChangedWorks"}}
    w_removeSiteItemTexts{{"removeSiteItemTexts"}}
    w_removeSiteItems{{"removeSiteItems"}}
    w_renameFandoms{{"renameFandoms"}}
    w_searchAuthorDuplicates{{"searchAuthorDuplicates"}}
    w_searchDuplicates{{"searchDuplicates"}}
    w_searchFieldModelAnew{{"searchFieldModelAnew"}}
    w_weighParts{{"weighParts"}}
    w_writeListIndex{{"writeListIndex"}}
    o_background --> e_SiteStoreOpenEvent
    o_background --> e_TypeStoreOpenEvent
    o_job__ --> e_SiteFandomParentChangeEvent
    o_job__ --> e_SiteFandomSynonymChangeEvent
    o_job__ --> e_SiteItemChapterChangeEvent
    o_job__ --> e_SiteItemPictureListEvent
    o_job__ --> e_SiteItemRemoveEvent
    o_job__ --> e_SiteItemWriteEvent
    o_job__ --> e_SiteSeriesPageChangeEvent
    o_job__ --> e_SiteTagParentChangeEvent
    o_job__ --> e_SiteTagSynonymChangeEvent
    o_job__ --> e_TagChangeEvent
    o_job__ --> e_WorkGroupChangeEvent
    o_job__ --> e_WorkSeriesChangeEvent
    o_job__ --> w_fitGradeModels
    o_job__ --> w_removeSiteItems
    o_pictures --> e_SiteFandomParentChangeEvent
    o_pictures --> e_SiteFandomSynonymChangeEvent
    o_pictures --> e_SiteItemChapterChangeEvent
    o_pictures --> e_SiteItemPictureDownloadEvent
    o_pictures --> e_SiteItemPictureListEvent
    o_pictures --> e_SiteItemRemoveEvent
    o_pictures --> e_SiteItemWriteEvent
    o_pictures --> e_SiteSeriesPageChangeEvent
    o_pictures --> e_SiteTagParentChangeEvent
    o_pictures --> e_SiteTagSynonymChangeEvent
    o_pictures --> e_TagChangeEvent
    o_pictures --> e_WorkGroupChangeEvent
    o_pictures --> e_WorkSeriesChangeEvent
    o_pictures --> w_removeSiteItems
    o_reparse --> e_SiteFandomParentChangeEvent
    o_reparse --> e_SiteFandomSynonymChangeEvent
    o_reparse --> e_SiteItemChapterChangeEvent
    o_reparse --> e_SiteItemPictureListEvent
    o_reparse --> e_SiteItemRemoveEvent
    o_reparse --> e_SiteItemWriteEvent
    o_reparse --> e_SiteSeriesPageChangeEvent
    o_reparse --> e_SiteTagParentChangeEvent
    o_reparse --> e_SiteTagSynonymChangeEvent
    o_reparse --> e_TagChangeEvent
    o_reparse --> e_WorkGroupChangeEvent
    o_reparse --> e_WorkSeriesChangeEvent
    o_reparse --> w_removeSiteItems
    o_stage_run --> w_encodeSiteItemCasts
    o_stage_run --> w_encodeSiteItemTexts
    o_stage_run --> w_fillWorkFields
    o_stage_run --> w_indexWorkTexts
    o_stage_run --> w_makeSiteItemSetVectors
    o_stage_run --> w_makeWorkManners
    o_stage_run --> w_predictWorks
    o_start --> e_SiteFandomParentChangeEvent
    o_start --> e_SiteFandomSynonymChangeEvent
    o_start --> e_SiteItemChapterChangeEvent
    o_start --> e_SiteItemPictureListEvent
    o_start --> e_SiteItemRemoveEvent
    o_start --> e_SiteItemWriteEvent
    o_start --> e_SiteSeriesPageChangeEvent
    o_start --> e_SiteStoreOpenEvent
    o_start --> e_SiteTagParentChangeEvent
    o_start --> e_SiteTagSynonymChangeEvent
    o_start --> e_TagChangeEvent
    o_start --> e_TypeStoreOpenEvent
    o_start --> e_WorkGroupChangeEvent
    o_start --> e_WorkSeriesChangeEvent
    o_start --> w_countFandomWorks
    o_start --> w_eraseDifferentInSeries
    o_start --> w_keepOutWorks
    o_start --> w_removeSiteItems
    o_tags_above --> w_nameTags
    o_universes_languages --> e_CharacterRelationChangeEvent
    o_universes_languages --> e_UniverseChangeEvent
    o_universes_languages --> e_WorkChangeEvent
    e_AuthorMannerChangeEvent --> w_measureWorkSizes
    e_CharacterRelationChangeEvent --> w_applyDictionaryChanges
    e_CharacterRelationChangeEvent --> w_fitFieldModels
    e_FandomRelationChangeEvent --> w_fitFandomLikeness
    e_FandomVectorChangeEvent --> w_fitFandomLikeness
    e_FieldModelFitEvent --> w_fillWorkFields
    e_FullTextCentreFitEvent --> w_encodeSiteItemChapters
    e_FullTextCentreFitEvent --> w_encodeSiteItemTexts
    e_PieceProjectionFitEvent --> w_encodeSiteItemChapters
    e_PieceProjectionFitEvent --> w_encodeSiteItemTexts
    e_PieceProjectionFitEvent --> w_encodeTagNames
    e_RatedWorkValueFillEvent --> w_fitGradeModels
    e_SearchJudgmentEvent --> w_fitSearchWeights
    e_SiteFandomBindingChangeEvent --> e_FandomRelationChangeEvent
    e_SiteFandomBindingChangeEvent --> e_UniverseChangeEvent
    e_SiteFandomBindingChangeEvent --> e_WorkChangeEvent
    e_SiteFandomBindingChangeEvent --> w_nameFandoms
    e_SiteFandomBindingChangeEvent --> w_renameFandoms
    e_SiteFandomParentChangeEvent --> e_FandomRelationChangeEvent
    e_SiteFandomParentChangeEvent --> e_UniverseChangeEvent
    e_SiteFandomParentChangeEvent --> e_WorkChangeEvent
    e_SiteFandomParentChangeEvent --> w_renameFandoms
    e_SiteFandomSynonymChangeEvent --> e_FandomRelationChangeEvent
    e_SiteFandomSynonymChangeEvent --> e_UniverseChangeEvent
    e_SiteFandomSynonymChangeEvent --> e_WorkChangeEvent
    e_SiteFandomSynonymChangeEvent --> w_renameFandoms
    e_SiteItemCastEncodeEvent --> w_fitFieldModels
    e_SiteItemChapterChangeEvent --> e_WorkFieldChangeEvent
    e_SiteItemChapterChangeEvent --> w_encodeSiteItemChapters
    e_SiteItemChapterChangeEvent --> w_fitFieldModels
    e_SiteItemChapterChangeEvent --> w_fitFullTextCentre
    e_SiteItemChapterChangeEvent --> w_fitPieceProjection
    e_SiteItemChapterChangeEvent --> w_writeListIndex
    e_SiteItemMarkChangeEvent --> w_fitGradeModels
    e_SiteItemPictureAnalysisEvent --> w_fitGradeModels
    e_SiteItemPictureAnalysisEvent --> w_writeListIndex
    e_SiteItemPictureDownloadEvent --> w_analyseSiteItemPictures
    e_SiteItemRemoveEvent --> e_WorkChangeEvent
    e_SiteItemRemoveEvent --> w_fitGradeModels
    e_SiteItemRemoveEvent --> w_makeAuthorManners
    e_SiteItemRemoveEvent --> w_makeSeriesManners
    e_SiteItemRemoveEvent --> w_removeSiteItemTexts
    e_SiteItemRemoveEvent --> w_writeListIndex
    e_SiteItemSetVectorChangeEvent --> w_fitGradeModels
    e_SiteItemTextVectorChangeEvent --> w_dropOtherEncoderVectors
    e_SiteItemTextVectorChangeEvent --> w_fitFieldModels
    e_SiteItemWriteEvent --> e_SiteFandomBindingChangeEvent
    e_SiteItemWriteEvent --> e_SiteTagBindingChangeEvent
    e_SiteItemWriteEvent --> e_WorkChangeEvent
    e_SiteItemWriteEvent --> e_WorkFieldChangeEvent
    e_SiteItemWriteEvent --> e_WorkGroupChangeEvent
    e_SiteItemWriteEvent --> e_WorkSeriesChangeEvent
    e_SiteItemWriteEvent --> w_countFandomWorks
    e_SiteItemWriteEvent --> w_encodeFandomNames
    e_SiteItemWriteEvent --> w_keyNamedValues
    e_SiteItemWriteEvent --> w_letGoUnusedFandoms
    e_SiteItemWriteEvent --> w_makeAuthorManners
    e_SiteItemWriteEvent --> w_makeSeriesManners
    e_SiteItemWriteEvent --> w_renameFandoms
    e_SiteSeriesPageChangeEvent --> e_WorkSeriesChangeEvent
    e_SiteStoreOpenEvent --> w_analyseSiteItemPictures
    e_SiteStoreOpenEvent --> w_dropOtherEncoderVectors
    e_SiteStoreOpenEvent --> w_encodeFandomNames
    e_SiteStoreOpenEvent --> w_encodeSiteItemChapters
    e_SiteStoreOpenEvent --> w_relateTagsBySites
    e_SiteTagBindingChangeEvent --> w_encodeTagNames
    e_SiteTagBindingChangeEvent --> w_relateTagsBySites
    e_SiteTagParentChangeEvent --> w_relateTagsBySites
    e_SiteTagSynonymChangeEvent --> w_encodeFandomNames
    e_SiteTagSynonymChangeEvent --> w_encodeTagNames
    e_SiteTagSynonymChangeEvent --> w_nameTags
    e_SiteTagSynonymChangeEvent --> w_relateTagsBySites
    e_TagChangeEvent --> w_applyDictionaryChanges
    e_TagChangeEvent --> w_encodeTagNames
    e_TagChangeEvent --> w_fitFieldModels
    e_TagChangeEvent --> w_fitGradeModels
    e_TagChangeEvent --> w_measureWorkSizes
    e_TagTextAnswerEvent --> w_fitTagTextModel
    e_TypeStoreOpenEvent --> w_applyDictionaryChanges
    e_TypeStoreOpenEvent --> w_encodeSiteItemChapters
    e_TypeStoreOpenEvent --> w_encodeSiteItemTexts
    e_TypeStoreOpenEvent --> w_fitFullTextCentre
    e_TypeStoreOpenEvent --> w_fitGradeModels
    e_TypeStoreOpenEvent --> w_fitPieceProjection
    e_TypeStoreOpenEvent --> w_indexWorkTexts
    e_TypeStoreOpenEvent --> w_makeAuthorManners
    e_TypeStoreOpenEvent --> w_makeLanguageTops
    e_TypeStoreOpenEvent --> w_makeSeriesManners
    e_TypeStoreOpenEvent --> w_makeSiteItemSetVectors
    e_TypeStoreOpenEvent --> w_measureWorkSizes
    e_TypeStoreOpenEvent --> w_relistChangedWorks
    e_TypeStoreOpenEvent --> w_searchAuthorDuplicates
    e_TypeStoreOpenEvent --> w_searchDuplicates
    e_TypeStoreOpenEvent --> w_writeListIndex
    e_UniverseChangeEvent --> w_applyDictionaryChanges
    e_UniverseChangeEvent --> w_fitFieldModels
    e_UniverseChangeEvent --> w_nameFandoms
    e_WorkCastNameFillEvent --> w_fillWorkFields
    e_WorkChangeEvent --> w_fitFieldModels
    e_WorkChangeEvent --> w_nameTags
    e_WorkChangeEvent --> w_writeListIndex
    e_WorkDocumentWriteEvent --> w_encodeSiteItemCasts
    e_WorkDocumentWriteEvent --> w_encodeSiteItemTexts
    e_WorkDocumentWriteEvent --> w_fillWorkFields
    e_WorkDocumentWriteEvent --> w_fitFullTextCentre
    e_WorkDocumentWriteEvent --> w_indexWorkTexts
    e_WorkDocumentWriteEvent --> w_makeSiteItemSetVectors
    e_WorkDocumentWriteEvent --> w_makeWorkManners
    e_WorkDocumentWriteEvent --> w_measureWorkSizes
    e_WorkDocumentWriteEvent --> w_predictWorks
    e_WorkFieldChangeEvent --> w_fitFieldModels
    e_WorkFieldChangeEvent --> w_fitGradeModels
    e_WorkFieldChangeEvent --> w_relistChangedWorks
    e_WorkFieldFillEvent --> w_makeWorkManners
    e_WorkFieldFillEvent --> w_predictWorks
    e_WorkGradeChangeEvent --> w_fitGradeModels
    e_WorkGradeChangeEvent --> w_nameTags
    e_WorkGradeChangeEvent --> w_relistChangedWorks
    e_WorkGroupChangeEvent --> e_WorkSeriesChangeEvent
    e_WorkGroupChangeEvent --> w_makeAuthorManners
    e_WorkGroupChangeEvent --> w_makeSeriesManners
    e_WorkGroupChangeEvent --> w_relistChangedWorks
    e_WorkInterestChangeEvent --> w_fitGradeModels
    e_WorkInterestChangeEvent --> w_relistChangedWorks
    e_WorkMannerChangeEvent --> w_fitGradeModels
    e_WorkMannerFillEvent --> w_predictWorks
    e_WorkRelationChangeEvent --> w_eraseDifferentInSeries
    e_WorkSeriesChangeEvent --> w_eraseDifferentInSeries
    e_WorkSetVectorFillEvent --> w_fillWorkFields
    e_WorkSetVectorFillEvent --> w_predictWorks
    e_WorkTextVectorFillEvent --> w_fillWorkFields
    e_WorkTextVectorFillEvent --> w_predictWorks
    w_analyseSiteItemPictures --> e_SiteItemPictureAnalysisEvent
    w_applyDictionaryChanges --> w_writeListIndex
    w_compareGradeScorers --> w_readScorerInput
    w_compareInterestScorers --> w_readScorerInput
    w_encodeFandomNames --> e_FandomVectorChangeEvent
    w_encodeSiteItemCasts --> e_SiteItemCastEncodeEvent
    w_encodeSiteItemCasts --> e_WorkCastNameFillEvent
    w_encodeSiteItemTexts --> e_SiteItemTextVectorChangeEvent
    w_encodeSiteItemTexts --> e_WorkTextVectorFillEvent
    w_fillWorkFields --> e_RatedWorkValueFillEvent
    w_fillWorkFields --> e_WorkFieldFillEvent
    w_fitFieldModels --> e_FieldModelFitEvent
    w_fitFullTextCentre --> e_FullTextCentreFitEvent
    w_fitGradeModels --> w_predictWorks
    w_fitPieceProjection --> e_PieceProjectionFitEvent
    w_fitSearchWeights --> w_fitFullTextCentre
    w_keepOutWorks --> e_SiteItemRemoveEvent
    w_keepOutWorks --> e_WorkSeriesChangeEvent
    w_keepOutWorks --> w_removeSiteItems
    w_makeAuthorManners --> e_AuthorMannerChangeEvent
    w_makeAuthorManners --> e_WorkMannerChangeEvent
    w_makeSeriesManners --> e_AuthorMannerChangeEvent
    w_makeSeriesManners --> e_WorkMannerChangeEvent
    w_makeSiteItemSetVectors --> e_SiteItemSetVectorChangeEvent
    w_makeSiteItemSetVectors --> e_WorkSetVectorFillEvent
    w_makeSiteItemSetVectors --> w_fitSetDirections
    w_makeWorkManners --> e_AuthorMannerChangeEvent
    w_makeWorkManners --> e_WorkMannerChangeEvent
    w_makeWorkManners --> e_WorkMannerFillEvent
    w_makeWorkManners --> w_makeLanguageTops
    w_nameTags --> w_countTags
    w_relateTagsBySites --> e_TagChangeEvent
    w_relateTagsBySites --> e_WorkChangeEvent
    w_relateTagsBySites --> w_nameTags
    w_relistChangedWorks --> w_writeListIndex
    w_removeSiteItems --> e_SiteItemRemoveEvent
    w_removeSiteItems --> e_WorkSeriesChangeEvent
    w_searchFieldModelAnew --> e_FieldModelFitEvent
    w_searchFieldModelAnew --> w_fitFieldModels
    w_writeListIndex --> e_WorkDocumentWriteEvent
```

## The requests

| Request | Events | Works |
|---|---|---|
| `addUniverse` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `answerAuthors` | WorkGroupChangeEvent | — |
| `answerCharacter` | WorkFieldChangeEvent | — |
| `answerDuplicate` | WorkGradeChangeEvent, WorkGroupChangeEvent, WorkInterestChangeEvent, WorkRelationChangeEvent | fitDuplicateModel |
| `answerMarking` | WorkFieldChangeEvent | — |
| `answerPairing` | WorkFieldChangeEvent | — |
| `answerTag` | TagChangeEvent, WorkChangeEvent, WorkFieldChangeEvent | nameTags |
| `answerTagByText` | TagTextAnswerEvent, WorkFieldChangeEvent | — |
| `answerUniverse` | WorkFieldChangeEvent | — |
| `bindSiteFandom` | FandomRelationChangeEvent, UniverseChangeEvent | renameFandoms |
| `bindSiteTag` | TagChangeEvent, WorkChangeEvent | nameTags |
| `bindTagEntry` | TagChangeEvent, WorkChangeEvent | nameTags |
| `bindUniverseEntry` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `cancelJob` | SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemoveEvent, SiteItemWriteEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent, WorkSeriesChangeEvent | removeSiteItems |
| `capturePage` | SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemoveEvent, SiteItemWriteEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent, WorkSeriesChangeEvent | removeSiteItems |
| `chooseAuthorPairMethod` | — | searchAuthorDuplicates |
| `chooseCharacterOriginal` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `chooseFacetCast` | — | fitFieldModels, searchFieldModelAnew |
| `chooseFacetMethod` | — | fitFieldModels, searchFieldModelAnew |
| `chooseInterestScorer` | — | fitGradeModels |
| `choosePairMethod` | — | fitDuplicateModel, searchDuplicates |
| `chooseSameCharacter` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `chooseScorer` | — | fitGradeModels |
| `chooseUniverseCharacters` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `chooseUniverseClass` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `chooseUniverseEntry` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `completeFacet` | WorkFieldChangeEvent | — |
| `correctFacet` | WorkFieldChangeEvent | — |
| `createTagAbove` | TagChangeEvent, WorkChangeEvent | nameTags |
| `fitFandomLikeness` | — | fitFandomLikeness |
| `fitPairModels` | — | fitDuplicateModel |
| `fitSearch` | — | fitSearchWeights |
| `getExplanation` | — | fitHeldOutModel |
| `getHeldOut` | — | fitHeldOutModel |
| `getItemFacets` | SiteItemTextVectorChangeEvent | — |
| `getItemPrediction` | SiteItemTextVectorChangeEvent | — |
| `getPage` | SiteItemTextVectorChangeEvent | — |
| `getPicture` | SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemoveEvent, SiteItemWriteEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent, WorkSeriesChangeEvent | removeSiteItems |
| `giveMatchFeedback` | SiteItemMarkChangeEvent | — |
| `ignoreTag` | TagChangeEvent | — |
| `judgeSearch` | SearchJudgmentEvent | — |
| `judgeTagEntryTooGeneral` | — | nameTags |
| `keepOutTag` | — | keepOutWorks |
| `letGoSiteFandom` | UniverseChangeEvent | renameFandoms |
| `linkItem` | WorkChangeEvent, WorkGradeChangeEvent, WorkInterestChangeEvent | fitGradeModels |
| `listHierarchyOffers` | — | nameTags |
| `listItems` | — | fitFullTextCentre |
| `listJobs` | SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemoveEvent, SiteItemWriteEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent, WorkSeriesChangeEvent | removeSiteItems |
| `markCharacter` | WorkFieldChangeEvent | — |
| `markInterest` | WorkInterestChangeEvent | — |
| `markPicture` | SiteItemMarkChangeEvent | — |
| `markReview` | SiteItemMarkChangeEvent | — |
| `measurePartWorth` | — | measurePartWorth |
| `measureWeighing` | — | weighParts |
| `mergeCharacter` | CharacterRelationChangeEvent, WorkChangeEvent | — |
| `nameTag` | TagChangeEvent, WorkChangeEvent | — |
| `nameUniverse` | FandomRelationChangeEvent, UniverseChangeEvent | renameFandoms |
| `nameUniverseEntry` | UniverseChangeEvent | — |
| `placeTagsInUniverse` | TagChangeEvent | — |
| `rateItem` | WorkGradeChangeEvent | — |
| `refreshItem` | SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemoveEvent, SiteItemWriteEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent, WorkSeriesChangeEvent | removeSiteItems |
| `refreshTagEntries` | TagChangeEvent, WorkChangeEvent | nameTags |
| `refreshUniverse` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `relateTags` | TagChangeEvent, WorkChangeEvent | nameTags |
| `relateUniverses` | FandomRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | renameFandoms |
| `removeItem` | SiteItemRemoveEvent, WorkSeriesChangeEvent | removeSiteItems |
| `resetCharacterOriginal` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `resetSameCharacter` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `resetUniverseClass` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `resetUniverseEntry` | CharacterRelationChangeEvent, UniverseChangeEvent, WorkChangeEvent | — |
| `searchAuthorDuplicates` | — | searchAuthorDuplicates |
| `searchDuplicates` | — | searchDuplicates |
| `searchFacetModel` | — | fitFieldModels, searchFieldModelAnew |
| `splitCharacter` | CharacterRelationChangeEvent, WorkChangeEvent | — |
| `startAuthorPairComparison` | — | compareAuthorPairMethods |
| `startFacetComparison` | — | compareFieldMethods |
| `startFandomWayComparison` | — | compareFandomWays |
| `startJob` | SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemoveEvent, SiteItemWriteEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent, WorkSeriesChangeEvent | removeSiteItems |
| `startPairComparison` | — | comparePairMethods |
| `startScorerComparison` | — | compareGradeScorers, compareInterestScorers |
| `takeOutOfSeries` | WorkGroupChangeEvent | — |
| `takeOutSiteAuthor` | WorkGroupChangeEvent | — |
| `trainModel` | — | fitGradeModels |
| `unanswerCharacter` | WorkFieldChangeEvent | — |
| `unanswerDuplicate` | WorkGroupChangeEvent | fitDuplicateModel |
| `unanswerMarking` | WorkFieldChangeEvent | — |
| `unanswerPairing` | WorkFieldChangeEvent | — |
| `unanswerTag` | WorkFieldChangeEvent | — |
| `unanswerUniverse` | WorkFieldChangeEvent | — |
| `uncompleteFacet` | WorkFieldChangeEvent | — |
| `uncorrectFacet` | WorkFieldChangeEvent | — |
| `undoDuplicateWord` | WorkGradeChangeEvent, WorkGroupChangeEvent, WorkInterestChangeEvent, WorkRelationChangeEvent | fitDuplicateModel |
| `unlinkItem` | WorkChangeEvent | fitGradeModels |
| `unmarkInterest` | WorkInterestChangeEvent | — |
| `unmarkPicture` | SiteItemMarkChangeEvent | — |
| `unmarkReview` | SiteItemMarkChangeEvent | — |
| `unrateItem` | WorkGradeChangeEvent | — |
