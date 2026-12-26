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
    e_AnsweredWorkFieldFillEvent["AnsweredWorkFieldFillEvent"]
    e_AuthorMannerChangeEvent["AuthorMannerChangeEvent"]
    e_AuthorWorksChangeEvent["AuthorWorksChangeEvent"]
    e_CharacterRelationChangeEvent["CharacterRelationChangeEvent"]
    e_FandomRelationChangeEvent["FandomRelationChangeEvent"]
    e_FandomVectorChangeEvent["FandomVectorChangeEvent"]
    e_FieldModelFitEvent["FieldModelFitEvent"]
    e_FieldModelSearchEvent["FieldModelSearchEvent"]
    e_GradeModelFitEvent["GradeModelFitEvent"]
    e_InterestMarkedWorkFieldFillEvent["InterestMarkedWorkFieldFillEvent"]
    e_LanguageWordCountsChangeEvent["LanguageWordCountsChangeEvent"]
    e_RatedWorkFieldFillEvent["RatedWorkFieldFillEvent"]
    e_SearchJudgmentEvent["SearchJudgmentEvent"]
    e_SeriesWorksChangeEvent["SeriesWorksChangeEvent"]
    e_SiteFandomBindingChangeEvent["SiteFandomBindingChangeEvent"]
    e_SiteFandomParentChangeEvent["SiteFandomParentChangeEvent"]
    e_SiteFandomSynonymChangeEvent["SiteFandomSynonymChangeEvent"]
    e_SiteItemCastEncodeEvent["SiteItemCastEncodeEvent"]
    e_SiteItemChapterChangeEvent["SiteItemChapterChangeEvent"]
    e_SiteItemMarkChangeEvent["SiteItemMarkChangeEvent"]
    e_SiteItemPictureAnalysisEvent["SiteItemPictureAnalysisEvent"]
    e_SiteItemPictureDownloadEvent["SiteItemPictureDownloadEvent"]
    e_SiteItemPictureListEvent["SiteItemPictureListEvent"]
    e_SiteItemRemovalAskEvent["SiteItemRemovalAskEvent"]
    e_SiteItemRemoveEvent["SiteItemRemoveEvent"]
    e_SiteItemSetVectorChangeEvent["SiteItemSetVectorChangeEvent"]
    e_SiteItemTextVectorChangeEvent["SiteItemTextVectorChangeEvent"]
    e_SiteItemValueChangeEvent["SiteItemValueChangeEvent"]
    e_SiteItemWriteEvent["SiteItemWriteEvent"]
    e_SitePageReadEvent["SitePageReadEvent"]
    e_SiteSeriesPageChangeEvent["SiteSeriesPageChangeEvent"]
    e_SiteStoreOpenEvent["SiteStoreOpenEvent"]
    e_SiteTagBindingChangeEvent["SiteTagBindingChangeEvent"]
    e_SiteTagParentChangeEvent["SiteTagParentChangeEvent"]
    e_SiteTagSynonymChangeEvent["SiteTagSynonymChangeEvent"]
    e_TagChangeEvent["TagChangeEvent"]
    e_TagNameChangeEvent["TagNameChangeEvent"]
    e_TagTextAnswerEvent["TagTextAnswerEvent"]
    e_TypeStoreOpenEvent["TypeStoreOpenEvent"]
    e_UniverseChangeEvent["UniverseChangeEvent"]
    e_WorkChapterTextChangeEvent["WorkChapterTextChangeEvent"]
    e_WorkDocumentWriteEvent["WorkDocumentWriteEvent"]
    e_WorkFieldChangeEvent["WorkFieldChangeEvent"]
    e_WorkFieldFillEvent["WorkFieldFillEvent"]
    e_WorkGradeChangeEvent["WorkGradeChangeEvent"]
    e_WorkGroupChangeEvent["WorkGroupChangeEvent"]
    e_WorkInterestChangeEvent["WorkInterestChangeEvent"]
    e_WorkLanguageChangeEvent["WorkLanguageChangeEvent"]
    e_WorkMannerChangeEvent["WorkMannerChangeEvent"]
    e_WorkMannerFillEvent["WorkMannerFillEvent"]
    e_WorkSeriesJoinEvent["WorkSeriesJoinEvent"]
    e_WorkWordStatisticsChangeEvent["WorkWordStatisticsChangeEvent"]
    w_analyseSiteItemPictures{{"analyseSiteItemPictures"}}
    w_applyDictionaryChanges{{"applyDictionaryChanges"}}
    w_cleanCapturedPages{{"cleanCapturedPages"}}
    w_compareAuthorPairMethods{{"compareAuthorPairMethods"}}
    w_compareFandomWays{{"compareFandomWays"}}
    w_compareFieldMethods{{"compareFieldMethods"}}
    w_compareGradeScorers{{"compareGradeScorers"}}
    w_compareInterestScorers{{"compareInterestScorers"}}
    w_comparePairMethods{{"comparePairMethods"}}
    w_countFandomWorks{{"countFandomWorks"}}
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
    w_fitGradeModels{{"fitGradeModels"}}
    w_fitHeldOutModel{{"fitHeldOutModel"}}
    w_fitSearchWeights{{"fitSearchWeights"}}
    w_fitTagTextModel{{"fitTagTextModel"}}
    w_indexChapterTexts{{"indexChapterTexts"}}
    w_indexSiteFields{{"indexSiteFields"}}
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
    w_predictWorksByGrade{{"predictWorksByGrade"}}
    w_predictWorksByInterest{{"predictWorksByInterest"}}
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
    o_job__ --> e_AuthorWorksChangeEvent
    o_job__ --> e_SiteFandomParentChangeEvent
    o_job__ --> e_SiteFandomSynonymChangeEvent
    o_job__ --> e_SiteItemChapterChangeEvent
    o_job__ --> e_SiteItemPictureListEvent
    o_job__ --> e_SiteItemRemovalAskEvent
    o_job__ --> e_SiteItemWriteEvent
    o_job__ --> e_SitePageReadEvent
    o_job__ --> e_SiteSeriesPageChangeEvent
    o_job__ --> e_SiteTagParentChangeEvent
    o_job__ --> e_SiteTagSynonymChangeEvent
    o_job__ --> e_TagChangeEvent
    o_job__ --> e_WorkGroupChangeEvent
    o_job__ --> w_fitGradeModels
    o_pictures --> e_AuthorWorksChangeEvent
    o_pictures --> e_SiteFandomParentChangeEvent
    o_pictures --> e_SiteFandomSynonymChangeEvent
    o_pictures --> e_SiteItemChapterChangeEvent
    o_pictures --> e_SiteItemPictureDownloadEvent
    o_pictures --> e_SiteItemPictureListEvent
    o_pictures --> e_SiteItemRemovalAskEvent
    o_pictures --> e_SiteItemWriteEvent
    o_pictures --> e_SitePageReadEvent
    o_pictures --> e_SiteSeriesPageChangeEvent
    o_pictures --> e_SiteTagParentChangeEvent
    o_pictures --> e_SiteTagSynonymChangeEvent
    o_pictures --> e_TagChangeEvent
    o_pictures --> e_WorkGroupChangeEvent
    o_reparse --> e_AuthorWorksChangeEvent
    o_reparse --> e_SiteFandomParentChangeEvent
    o_reparse --> e_SiteFandomSynonymChangeEvent
    o_reparse --> e_SiteItemChapterChangeEvent
    o_reparse --> e_SiteItemPictureListEvent
    o_reparse --> e_SiteItemRemovalAskEvent
    o_reparse --> e_SiteItemWriteEvent
    o_reparse --> e_SitePageReadEvent
    o_reparse --> e_SiteSeriesPageChangeEvent
    o_reparse --> e_SiteTagParentChangeEvent
    o_reparse --> e_SiteTagSynonymChangeEvent
    o_reparse --> e_TagChangeEvent
    o_reparse --> e_WorkGroupChangeEvent
    o_stage_run --> w_fillWorkFields
    o_stage_run --> w_makeWorkManners
    o_stage_run --> w_predictWorks
    o_start --> e_AuthorWorksChangeEvent
    o_start --> e_SiteFandomParentChangeEvent
    o_start --> e_SiteFandomSynonymChangeEvent
    o_start --> e_SiteItemChapterChangeEvent
    o_start --> e_SiteItemPictureListEvent
    o_start --> e_SiteItemRemovalAskEvent
    o_start --> e_SiteItemWriteEvent
    o_start --> e_SitePageReadEvent
    o_start --> e_SiteSeriesPageChangeEvent
    o_start --> e_SiteStoreOpenEvent
    o_start --> e_SiteTagParentChangeEvent
    o_start --> e_SiteTagSynonymChangeEvent
    o_start --> e_TagChangeEvent
    o_start --> e_TypeStoreOpenEvent
    o_start --> e_WorkGroupChangeEvent
    o_start --> w_countFandomWorks
    o_start --> w_eraseDifferentInSeries
    o_start --> w_keepOutWorks
    o_tags_above --> w_nameTags
    o_universes_languages --> e_CharacterRelationChangeEvent
    o_universes_languages --> e_UniverseChangeEvent
    e_AuthorMannerChangeEvent --> w_measureWorkSizes
    e_AuthorWorksChangeEvent --> w_makeAuthorManners
    e_CharacterRelationChangeEvent --> w_applyDictionaryChanges
    e_CharacterRelationChangeEvent --> w_fitFieldModels
    e_FandomRelationChangeEvent --> w_fitFandomLikeness
    e_FandomVectorChangeEvent --> w_fitFandomLikeness
    e_FieldModelFitEvent --> w_fillWorkFields
    e_FieldModelSearchEvent --> w_fitFieldModels
    e_GradeModelFitEvent --> w_predictWorks
    e_GradeModelFitEvent --> w_predictWorksByGrade
    e_GradeModelFitEvent --> w_predictWorksByInterest
    e_InterestMarkedWorkFieldFillEvent --> w_fitGradeModels
    e_LanguageWordCountsChangeEvent --> w_makeLanguageTops
    e_RatedWorkFieldFillEvent --> w_fitGradeModels
    e_SearchJudgmentEvent --> w_fitSearchWeights
    e_SeriesWorksChangeEvent --> w_makeSeriesManners
    e_SiteFandomBindingChangeEvent --> e_FandomRelationChangeEvent
    e_SiteFandomBindingChangeEvent --> e_UniverseChangeEvent
    e_SiteFandomBindingChangeEvent --> w_nameFandoms
    e_SiteFandomBindingChangeEvent --> w_renameFandoms
    e_SiteFandomParentChangeEvent --> e_FandomRelationChangeEvent
    e_SiteFandomParentChangeEvent --> e_UniverseChangeEvent
    e_SiteFandomParentChangeEvent --> w_renameFandoms
    e_SiteFandomSynonymChangeEvent --> e_FandomRelationChangeEvent
    e_SiteFandomSynonymChangeEvent --> e_UniverseChangeEvent
    e_SiteFandomSynonymChangeEvent --> w_renameFandoms
    e_SiteItemCastEncodeEvent --> w_fitFieldModels
    e_SiteItemCastEncodeEvent --> w_writeListIndex
    e_SiteItemChapterChangeEvent --> e_WorkFieldChangeEvent
    e_SiteItemChapterChangeEvent --> w_encodeSiteItemChapters
    e_SiteItemChapterChangeEvent --> w_fitFieldModels
    e_SiteItemChapterChangeEvent --> w_indexChapterTexts
    e_SiteItemChapterChangeEvent --> w_writeListIndex
    e_SiteItemMarkChangeEvent --> w_fitGradeModels
    e_SiteItemPictureAnalysisEvent --> w_fitGradeModels
    e_SiteItemPictureAnalysisEvent --> w_makeSiteItemSetVectors
    e_SiteItemPictureAnalysisEvent --> w_writeListIndex
    e_SiteItemPictureDownloadEvent --> w_analyseSiteItemPictures
    e_SiteItemRemovalAskEvent --> w_removeSiteItems
    e_SiteItemRemoveEvent --> w_fitFieldModels
    e_SiteItemRemoveEvent --> w_fitGradeModels
    e_SiteItemRemoveEvent --> w_nameTags
    e_SiteItemRemoveEvent --> w_removeSiteItemTexts
    e_SiteItemRemoveEvent --> w_writeListIndex
    e_SiteItemSetVectorChangeEvent --> w_fitGradeModels
    e_SiteItemSetVectorChangeEvent --> w_writeListIndex
    e_SiteItemTextVectorChangeEvent --> w_dropOtherEncoderVectors
    e_SiteItemTextVectorChangeEvent --> w_fitFieldModels
    e_SiteItemTextVectorChangeEvent --> w_writeListIndex
    e_SiteItemValueChangeEvent --> w_writeListIndex
    e_SiteItemWriteEvent --> e_AuthorWorksChangeEvent
    e_SiteItemWriteEvent --> e_SeriesWorksChangeEvent
    e_SiteItemWriteEvent --> e_SiteFandomBindingChangeEvent
    e_SiteItemWriteEvent --> e_SiteTagBindingChangeEvent
    e_SiteItemWriteEvent --> e_WorkFieldChangeEvent
    e_SiteItemWriteEvent --> e_WorkGroupChangeEvent
    e_SiteItemWriteEvent --> e_WorkSeriesJoinEvent
    e_SiteItemWriteEvent --> w_countFandomWorks
    e_SiteItemWriteEvent --> w_encodeFandomNames
    e_SiteItemWriteEvent --> w_encodeSiteItemCasts
    e_SiteItemWriteEvent --> w_encodeSiteItemTexts
    e_SiteItemWriteEvent --> w_fitFieldModels
    e_SiteItemWriteEvent --> w_indexSiteFields
    e_SiteItemWriteEvent --> w_keyNamedValues
    e_SiteItemWriteEvent --> w_letGoUnusedFandoms
    e_SiteItemWriteEvent --> w_makeSiteItemSetVectors
    e_SiteItemWriteEvent --> w_nameTags
    e_SiteItemWriteEvent --> w_renameFandoms
    e_SiteItemWriteEvent --> w_writeListIndex
    e_SitePageReadEvent --> w_cleanCapturedPages
    e_SiteSeriesPageChangeEvent --> e_SeriesWorksChangeEvent
    e_SiteSeriesPageChangeEvent --> e_WorkSeriesJoinEvent
    e_SiteStoreOpenEvent --> w_analyseSiteItemPictures
    e_SiteStoreOpenEvent --> w_cleanCapturedPages
    e_SiteStoreOpenEvent --> w_dropOtherEncoderVectors
    e_SiteStoreOpenEvent --> w_encodeFandomNames
    e_SiteStoreOpenEvent --> w_encodeSiteItemCasts
    e_SiteStoreOpenEvent --> w_encodeSiteItemChapters
    e_SiteStoreOpenEvent --> w_encodeSiteItemTexts
    e_SiteStoreOpenEvent --> w_indexChapterTexts
    e_SiteStoreOpenEvent --> w_indexSiteFields
    e_SiteStoreOpenEvent --> w_makeSiteItemSetVectors
    e_SiteStoreOpenEvent --> w_relateTagsBySites
    e_SiteStoreOpenEvent --> w_removeSiteItems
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
    e_TagChangeEvent --> w_nameTags
    e_TagNameChangeEvent --> e_SiteItemValueChangeEvent
    e_TagTextAnswerEvent --> w_fitTagTextModel
    e_TypeStoreOpenEvent --> w_applyDictionaryChanges
    e_TypeStoreOpenEvent --> w_encodeSiteItemChapters
    e_TypeStoreOpenEvent --> w_encodeSiteItemTexts
    e_TypeStoreOpenEvent --> w_fitGradeModels
    e_TypeStoreOpenEvent --> w_indexChapterTexts
    e_TypeStoreOpenEvent --> w_indexSiteFields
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
    e_WorkChapterTextChangeEvent --> w_makeWorkManners
    e_WorkDocumentWriteEvent --> w_fillWorkFields
    e_WorkDocumentWriteEvent --> w_measureWorkSizes
    e_WorkDocumentWriteEvent --> w_predictWorks
    e_WorkFieldChangeEvent --> w_fitFieldModels
    e_WorkFieldChangeEvent --> w_fitGradeModels
    e_WorkFieldChangeEvent --> w_relistChangedWorks
    e_WorkFieldFillEvent --> w_predictWorks
    e_WorkGradeChangeEvent --> w_fitGradeModels
    e_WorkGradeChangeEvent --> w_nameTags
    e_WorkGradeChangeEvent --> w_relistChangedWorks
    e_WorkGroupChangeEvent --> e_SeriesWorksChangeEvent
    e_WorkGroupChangeEvent --> e_WorkSeriesJoinEvent
    e_WorkGroupChangeEvent --> w_fitFieldModels
    e_WorkGroupChangeEvent --> w_nameTags
    e_WorkGroupChangeEvent --> w_relistChangedWorks
    e_WorkInterestChangeEvent --> w_fitGradeModels
    e_WorkInterestChangeEvent --> w_relistChangedWorks
    e_WorkLanguageChangeEvent --> w_makeWorkManners
    e_WorkMannerChangeEvent --> w_fitGradeModels
    e_WorkMannerFillEvent --> w_predictWorks
    e_WorkSeriesJoinEvent --> w_eraseDifferentInSeries
    e_WorkWordStatisticsChangeEvent --> w_makeAuthorManners
    e_WorkWordStatisticsChangeEvent --> w_makeSeriesManners
    w_analyseSiteItemPictures --> e_SiteItemPictureAnalysisEvent
    w_applyDictionaryChanges --> e_SiteItemValueChangeEvent
    w_encodeFandomNames --> e_FandomVectorChangeEvent
    w_encodeSiteItemCasts --> e_SiteItemCastEncodeEvent
    w_encodeSiteItemTexts --> e_SiteItemTextVectorChangeEvent
    w_fillWorkFields --> e_AnsweredWorkFieldFillEvent
    w_fillWorkFields --> e_InterestMarkedWorkFieldFillEvent
    w_fillWorkFields --> e_RatedWorkFieldFillEvent
    w_fillWorkFields --> e_WorkFieldFillEvent
    w_fillWorkFields --> e_WorkLanguageChangeEvent
    w_fitFieldModels --> e_FieldModelFitEvent
    w_fitGradeModels --> e_GradeModelFitEvent
    w_keepOutWorks --> e_SiteItemRemovalAskEvent
    w_makeAuthorManners --> e_AuthorMannerChangeEvent
    w_makeAuthorManners --> e_WorkMannerChangeEvent
    w_makeAuthorManners --> e_WorkMannerFillEvent
    w_makeSeriesManners --> e_WorkMannerChangeEvent
    w_makeSeriesManners --> e_WorkMannerFillEvent
    w_makeSiteItemSetVectors --> e_SiteItemSetVectorChangeEvent
    w_makeWorkManners --> e_LanguageWordCountsChangeEvent
    w_makeWorkManners --> e_WorkMannerChangeEvent
    w_makeWorkManners --> e_WorkMannerFillEvent
    w_makeWorkManners --> e_WorkWordStatisticsChangeEvent
    w_relateTagsBySites --> e_TagChangeEvent
    w_relistChangedWorks --> e_SiteItemValueChangeEvent
    w_removeSiteItems --> e_AuthorWorksChangeEvent
    w_removeSiteItems --> e_SeriesWorksChangeEvent
    w_removeSiteItems --> e_SiteItemRemoveEvent
    w_searchFieldModelAnew --> e_FieldModelFitEvent
    w_searchFieldModelAnew --> e_FieldModelSearchEvent
    w_writeListIndex --> e_WorkChapterTextChangeEvent
    w_writeListIndex --> e_WorkDocumentWriteEvent
    w_writeListIndex --> e_WorkLanguageChangeEvent
```

## The requests

| Request | Events | Works |
|---|---|---|
| `addUniverse` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `answerAuthors` | AuthorWorksChangeEvent, WorkGroupChangeEvent | — |
| `answerCharacter` | WorkFieldChangeEvent | — |
| `answerDuplicate` | WorkGradeChangeEvent, WorkGroupChangeEvent, WorkInterestChangeEvent | fitDuplicateModel |
| `answerMarking` | WorkFieldChangeEvent | — |
| `answerPairing` | WorkFieldChangeEvent | — |
| `answerTag` | TagChangeEvent, TagNameChangeEvent, WorkFieldChangeEvent | — |
| `answerTagByText` | TagTextAnswerEvent, WorkFieldChangeEvent | — |
| `answerUniverse` | WorkFieldChangeEvent | — |
| `bindSiteFandom` | FandomRelationChangeEvent, UniverseChangeEvent | renameFandoms |
| `bindSiteTag` | TagChangeEvent | — |
| `bindTagEntry` | TagChangeEvent, TagNameChangeEvent | — |
| `bindUniverseEntry` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `cancelJob` | AuthorWorksChangeEvent, SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemovalAskEvent, SiteItemWriteEvent, SitePageReadEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent | — |
| `capturePage` | AuthorWorksChangeEvent, SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemovalAskEvent, SiteItemWriteEvent, SitePageReadEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent | — |
| `chooseAuthorPairMethod` | — | searchAuthorDuplicates |
| `chooseCharacterOriginal` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `chooseFacetCast` | — | fitFieldModels, searchFieldModelAnew |
| `chooseFacetMethod` | — | fitFieldModels, searchFieldModelAnew |
| `chooseInterestScorer` | — | fitGradeModels |
| `choosePairMethod` | — | fitDuplicateModel, searchDuplicates |
| `chooseSameCharacter` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `chooseScorer` | — | fitGradeModels |
| `chooseUniverseCharacters` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `chooseUniverseClass` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `chooseUniverseEntry` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `completeFacet` | WorkFieldChangeEvent | — |
| `correctFacet` | WorkFieldChangeEvent | — |
| `createTagAbove` | TagChangeEvent | — |
| `fitFandomLikeness` | — | fitFandomLikeness |
| `fitPairModels` | — | fitDuplicateModel |
| `fitSearch` | — | fitSearchWeights |
| `getExplanation` | — | fitHeldOutModel |
| `getHeldOut` | — | fitHeldOutModel |
| `getItemFacets` | SiteItemTextVectorChangeEvent | — |
| `getItemPrediction` | SiteItemTextVectorChangeEvent | — |
| `getPage` | SiteItemTextVectorChangeEvent | — |
| `getPicture` | AuthorWorksChangeEvent, SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemovalAskEvent, SiteItemWriteEvent, SitePageReadEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent | — |
| `giveMatchFeedback` | SiteItemMarkChangeEvent | — |
| `ignoreTag` | TagChangeEvent | — |
| `judgeSearch` | SearchJudgmentEvent | — |
| `judgeTagEntryTooGeneral` | — | nameTags |
| `keepOutTag` | — | keepOutWorks |
| `letGoSiteFandom` | UniverseChangeEvent | renameFandoms |
| `linkItem` | WorkGradeChangeEvent, WorkInterestChangeEvent | fitGradeModels |
| `listHierarchyOffers` | — | nameTags |
| `listJobs` | AuthorWorksChangeEvent, SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemovalAskEvent, SiteItemWriteEvent, SitePageReadEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent | — |
| `markCharacter` | WorkFieldChangeEvent | — |
| `markInterest` | WorkInterestChangeEvent | — |
| `markPicture` | SiteItemMarkChangeEvent | — |
| `markReview` | SiteItemMarkChangeEvent | — |
| `measurePartWorth` | — | measurePartWorth |
| `measureWeighing` | — | weighParts |
| `mergeCharacter` | CharacterRelationChangeEvent | — |
| `nameTag` | TagChangeEvent, TagNameChangeEvent | — |
| `nameUniverse` | FandomRelationChangeEvent, UniverseChangeEvent | renameFandoms |
| `nameUniverseEntry` | UniverseChangeEvent | — |
| `placeTagsInUniverse` | TagChangeEvent | — |
| `rateItem` | WorkGradeChangeEvent | — |
| `refreshItem` | AuthorWorksChangeEvent, SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemovalAskEvent, SiteItemWriteEvent, SitePageReadEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent | — |
| `refreshTagEntries` | TagChangeEvent, TagNameChangeEvent | — |
| `refreshUniverse` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `relateTags` | TagChangeEvent | — |
| `relateUniverses` | FandomRelationChangeEvent, UniverseChangeEvent | renameFandoms |
| `removeItem` | SiteItemRemovalAskEvent | — |
| `resetCharacterOriginal` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `resetSameCharacter` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `resetUniverseClass` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `resetUniverseEntry` | CharacterRelationChangeEvent, UniverseChangeEvent | — |
| `searchAuthorDuplicates` | — | searchAuthorDuplicates |
| `searchDuplicates` | — | searchDuplicates |
| `searchFacetModel` | — | fitFieldModels, searchFieldModelAnew |
| `splitCharacter` | CharacterRelationChangeEvent | — |
| `startAuthorPairComparison` | — | compareAuthorPairMethods |
| `startFacetComparison` | — | compareFieldMethods |
| `startFandomWayComparison` | — | compareFandomWays |
| `startJob` | AuthorWorksChangeEvent, SiteFandomParentChangeEvent, SiteFandomSynonymChangeEvent, SiteItemChapterChangeEvent, SiteItemPictureListEvent, SiteItemRemovalAskEvent, SiteItemWriteEvent, SitePageReadEvent, SiteSeriesPageChangeEvent, SiteTagParentChangeEvent, SiteTagSynonymChangeEvent, TagChangeEvent, WorkGroupChangeEvent | — |
| `startPairComparison` | — | comparePairMethods |
| `startScorerComparison` | — | compareGradeScorers, compareInterestScorers |
| `takeOutOfSeries` | WorkGroupChangeEvent | — |
| `takeOutSiteAuthor` | AuthorWorksChangeEvent, WorkGroupChangeEvent | — |
| `trainModel` | — | fitGradeModels |
| `unanswerCharacter` | WorkFieldChangeEvent | — |
| `unanswerDuplicate` | WorkGroupChangeEvent | fitDuplicateModel |
| `unanswerMarking` | WorkFieldChangeEvent | — |
| `unanswerPairing` | WorkFieldChangeEvent | — |
| `unanswerTag` | WorkFieldChangeEvent | — |
| `unanswerUniverse` | WorkFieldChangeEvent | — |
| `uncompleteFacet` | WorkFieldChangeEvent | — |
| `uncorrectFacet` | WorkFieldChangeEvent | — |
| `undoDuplicateWord` | WorkGradeChangeEvent, WorkGroupChangeEvent, WorkInterestChangeEvent | fitDuplicateModel |
| `unlinkItem` | — | fitGradeModels |
| `unmarkInterest` | WorkInterestChangeEvent | — |
| `unmarkPicture` | SiteItemMarkChangeEvent | — |
| `unmarkReview` | SiteItemMarkChangeEvent | — |
| `unrateItem` | WorkGradeChangeEvent | — |
