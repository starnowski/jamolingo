# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

* [Unreleased](#unreleased)
* [0.11.3](#0113---2026-12-25)
* [0.11.2](#0112---2026-12-23)
* [0.11.1](#0111---2026-12-18)
* [0.11.0](#0110---2026-12-12)
* [0.10.3](#0103---2026-12-08)
* [0.10.2](#0102---2026-11-24)
* [0.10.1](#0101---2026-11-14)
* [0.10.0](#0100---2026-11-09)
* [0.9.1](#091---2026-08-12)
* [0.9.0](#090---2026-08-04)
* [0.8.1](#081---2026-03-19)
* [0.8.0](#080---2026-03-16)
* [0.7.0](#070---2026-03-06)
* [0.6.0](#060---2026-03-04)
* [0.5.1](#051---2026-03-03)
* [0.5.0](#050---2026-03-01)
* [0.4.1](#041---2026-01-26)
* [0.4.0](#040---2026-01-24)
* [0.3.0](#030---2026-01-21)
* [0.2.0](#020---2026-01-20)
* [0.1.0](#010---2026-01-18)

## [Unreleased]

## [0.11.3] - 2026-12-25

### Added

#### Core Module
*   Added backward-compatible default methods `getCurrentStages()`, `getPrecedingOperatorResults()`, `getCurrentOperatorResult()`, `getUrlParserMode()`, and `getEdmMongoContextFacade()` to `com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherContext` [80](https://github.com/starnowski/jamolingo/issues/80)
*   Added 7-argument constructor and `Builder` methods (`withCurrentStages`, `withPrecedingOperatorResults`, `withCurrentOperatorResult`, `withUrlParserMode`, `withEdmMongoContextFacade`) to `com.github.starnowski.jamolingo.core.operators.DefaultCustomAggregationPipelineEnricherContext` [80](https://github.com/starnowski/jamolingo/issues/80)
*   Added backward-compatible default method `isReplaceTargetOperatorResult()` to `com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult` [80](https://github.com/starnowski/jamolingo/issues/80)
*   Added 11-argument constructor and `withReplaceTargetOperatorResult(boolean)` builder method to `com.github.starnowski.jamolingo.core.operators.DefaultCustomOperatorResult` [80](https://github.com/starnowski/jamolingo/issues/80)
*   Added 4-argument `parse(UriInfo, ExpandOption, ExpandParserContext, UrlParserMode)` overload to `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser` [80](https://github.com/starnowski/jamolingo/issues/80)

### Changed

#### Core Module
*   Enhanced `com.github.starnowski.jamolingo.core.operators.url.UrlParser` to populate immutable enriched `CustomAggregationPipelineEnricherContext` snapshots across all operator and mode hooks in `LIST`, `COUNT`, and `LIST_COUNT` (`$facet`) modes, support opt-in `AFTER` operator result replacement/removal via `OlingoOperatorResult#isReplaceTargetOperatorResult()`, and propagate active `UrlParserMode` into `$expand` parsing [80](https://github.com/starnowski/jamolingo/issues/80)
*   Enhanced `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser` to populate isolated sub-pipeline `CustomAggregationPipelineEnricherContext` snapshots (including target `EdmMongoContextFacade` and propagated `UrlParserMode`) and support opt-in `AFTER` operator result replacement/removal inside `$lookup` pipelines [80](https://github.com/starnowski/jamolingo/issues/80)

## [0.11.2] - 2026-12-23

### Added

#### Core Module
*   Added default `getType()` method to `com.github.starnowski.jamolingo.core.context.MongoPathResolution` [78](https://github.com/starnowski/jamolingo/issues/78)
*   Added `KEY_PREDICATE` enum value to `com.github.starnowski.jamolingo.core.operators.OlingoOperatorType` [78](https://github.com/starnowski/jamolingo/issues/78)
*   Added `com.github.starnowski.jamolingo.core.operators.key.KeyPredicateOperatorResult` and `com.github.starnowski.jamolingo.core.operators.key.DefaultKeyPredicateOperatorResult` (including `empty()` and `Builder`) types [78](https://github.com/starnowski/jamolingo/issues/78)
*   Added `com.github.starnowski.jamolingo.core.operators.key.ODataKeyPredicatesToMongoMatchParser` type for translating OData single and composite entity key predicates into MongoDB `$match` stages and raw BSON filter queries [78](https://github.com/starnowski/jamolingo/issues/78)
*   Added default `isIncludeKeyPredicates()` method to `com.github.starnowski.jamolingo.core.operators.url.UrlParserContext` and `com.github.starnowski.jamolingo.core.operators.url.DefaultUrlParserContext`, along with a 17-argument constructor and `withIncludeKeyPredicates(boolean)` builder method on `DefaultUrlParserContext.Builder` [78](https://github.com/starnowski/jamolingo/issues/78)
*   Added 8-argument constructor accepting `com.github.starnowski.jamolingo.core.operators.key.ODataKeyPredicatesToMongoMatchParser` to `com.github.starnowski.jamolingo.core.operators.url.UrlParser` [78](https://github.com/starnowski/jamolingo/issues/78)

### Changed

#### Core Module
*   Updated `com.github.starnowski.jamolingo.core.context.DefaultEntityPropertiesMongoPathContext` and `com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade` to propagate `MongoPathEntry#getType()` via `MongoPathResolution#getType()` (including circular references and root path decoration) [78](https://github.com/starnowski/jamolingo/issues/78)
*   Enhanced `com.github.starnowski.jamolingo.core.operators.filter.DefaultLiteralToBsonConverter` to unescape OData doubled single quotes (`''` to `'`) and parse 64-bit `Long` literals before falling back to `Double` [78](https://github.com/starnowski/jamolingo/issues/78)
*   Enhanced `com.github.starnowski.jamolingo.core.operators.filter.DefaultODataToBsonConverter` to unwrap `BsonValue` wrappers, support case-insensitive `ObjectId` conversion with hex validation, validate/coerce numeric EDM types and `Edm.Boolean`, and parse `Edm.DateTimeOffset` with `OffsetDateTime.parse(...)` [78](https://github.com/starnowski/jamolingo/issues/78)
*   Updated `com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitor` to prefer non-blank `MongoPathResolution#getType()` over the EDM type when converting filter values [78](https://github.com/starnowski/jamolingo/issues/78)
*   Enhanced `com.github.starnowski.jamolingo.core.operators.url.UrlParser` to optionally include root entity key predicate `$match` stages (and `KEY_PREDICATE` custom enrichers) when `UrlParserContext#isIncludeKeyPredicates()` is `true`, while preserving MongoDB's `$search`-first rule [78](https://github.com/starnowski/jamolingo/issues/78)

## [0.11.1] - 2026-12-18

### Added

#### Core Module
*   Added `CUSTOM` enum value to `com.github.starnowski.jamolingo.core.operators.OlingoOperatorType` [73](https://github.com/starnowski/jamolingo/issues/73)
*   Added `com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherPosition` enum (`BEFORE`, `AFTER`) [73](https://github.com/starnowski/jamolingo/issues/73)
*   Added `com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricherContext` and `com.github.starnowski.jamolingo.core.operators.DefaultCustomAggregationPipelineEnricherContext` (including `Builder`) types [73](https://github.com/starnowski/jamolingo/issues/73)
*   Added `com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher` functional interface [73](https://github.com/starnowski/jamolingo/issues/73)
*   Added `com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnrichers` (including `Builder`, `EMPTY`, `merge`, `copyMap`, and `mergeMaps`) type [73](https://github.com/starnowski/jamolingo/issues/73)
*   Added `com.github.starnowski.jamolingo.core.operators.DefaultCustomOperatorResult` (including `Builder`) type [73](https://github.com/starnowski/jamolingo/issues/73)
*   Added `getGlobalCustomAggregationPipelineEnrichers()`, `getRootCustomAggregationPipelineEnrichers()`, and `getExpandCustomAggregationPipelineEnrichers()` methods to `com.github.starnowski.jamolingo.core.operators.url.UrlParserContext` and `com.github.starnowski.jamolingo.core.operators.url.DefaultUrlParserContext`, along with a 16-argument constructor and `withGlobalCustomAggregationPipelineEnrichers(...)`, `withRootCustomAggregationPipelineEnrichers(...)`, `withExpandCustomAggregationPipelineEnrichers(...)`, `addGlobalCustomAggregationPipelineEnricher*`, `addRootCustomAggregationPipelineEnricher*`, and `addExpandCustomAggregationPipelineEnricher*` builder methods on `DefaultUrlParserContext.Builder` [73](https://github.com/starnowski/jamolingo/issues/73)
*   Added `getGlobalCustomAggregationPipelineEnrichers()` and `getExpandCustomAggregationPipelineEnrichers()` methods to `com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext` and `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext`, along with a 24-argument constructor and `withGlobalCustomAggregationPipelineEnrichers(...)`, `withExpandCustomAggregationPipelineEnrichers(...)`, `addGlobalCustomAggregationPipelineEnricher*`, and `addExpandCustomAggregationPipelineEnricher*` builder methods on `DefaultExpandParserContext.Builder` [73](https://github.com/starnowski/jamolingo/issues/73)
*   Added `parse(UriInfo, ExpandOption, ExpandParserContext)` overload to `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser` [73](https://github.com/starnowski/jamolingo/issues/73)
*   Added `com.github.starnowski.jamolingo.core.operators.expand.CannotHandleExpandWithCustomEnrichersByGraphLookupException` type [73](https://github.com/starnowski/jamolingo/issues/73)

### Changed

#### Core Module
*   Enhanced `com.github.starnowski.jamolingo.core.operators.url.UrlParser` and `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser` to execute `BEFORE` and `AFTER` custom aggregation pipeline enrichers across `Global`, `Root`, and `Expand` scopes with scope-specific override over `Global` per `(OlingoOperatorType, CustomAggregationPipelineEnricherPosition)` [73](https://github.com/starnowski/jamolingo/issues/73)

## [0.11.0] - 2026-12-12

### Added

#### Core Module
*   Added `com.github.starnowski.jamolingo.core.operators.OlingoOperatorType` enum [67](https://github.com/starnowski/jamolingo/issues/67)
*   Added `getNestedOperatorResults()` and `getOperatorType()` methods to `com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult` [67](https://github.com/starnowski/jamolingo/issues/67)
*   Added `com.github.starnowski.jamolingo.core.operators.expand.ExpandNestedStageResult` and `com.github.starnowski.jamolingo.core.operators.expand.DefaultExpandNestedStageResult` (including `Builder`) types [67](https://github.com/starnowski/jamolingo/issues/67)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.ApplyNestedStageResult` and `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyNestedStageResult` (including `Builder`) types [67](https://github.com/starnowski/jamolingo/issues/67)
*   Added new constructor for `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyOperatorResult` accepting `java.util.List<com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult>` and `withNestedOperatorResults(List<OlingoOperatorResult>)` method to `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyOperatorResult.Builder` [67](https://github.com/starnowski/jamolingo/issues/67)
*   Added `getFacetOperatorResults()` default method to `com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult` [69](https://github.com/starnowski/jamolingo/issues/69)
*   Added new constructor for `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyNestedStageResult` accepting `java.util.Map<java.lang.String, java.util.List<com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult>>` and `withFacetOperatorResults(Map<String, List<OlingoOperatorResult>>)` method to `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyNestedStageResult.Builder` [69](https://github.com/starnowski/jamolingo/issues/69)
*   Added new constructor for `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyOperatorResult` accepting `java.util.Map<java.lang.String, java.util.List<com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult>>` and `withFacetOperatorResults(Map<String, List<OlingoOperatorResult>>)` method to `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyOperatorResult.Builder` [69](https://github.com/starnowski/jamolingo/issues/69)
*   Added new constructor for `com.github.starnowski.jamolingo.core.operators.expand.DefaultExpandNestedStageResult` accepting `java.util.Map<java.lang.String, java.util.List<com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult>>` and `withFacetOperatorResults(Map<String, List<OlingoOperatorResult>>)` method to `com.github.starnowski.jamolingo.core.operators.expand.DefaultExpandNestedStageResult.Builder` [69](https://github.com/starnowski/jamolingo/issues/69)
*   Added `URL_LIST`, `URL_COUNT`, and `URL_LIST_COUNT` enum values to `com.github.starnowski.jamolingo.core.operators.OlingoOperatorType` [71](https://github.com/starnowski/jamolingo/issues/71)
*   Added `com.github.starnowski.jamolingo.core.operators.url.UrlParserMode` enum [71](https://github.com/starnowski/jamolingo/issues/71)
*   Added `com.github.starnowski.jamolingo.core.operators.url.UrlResult` and `com.github.starnowski.jamolingo.core.operators.url.DefaultUrlResult` (including `Builder`) types [71](https://github.com/starnowski/jamolingo/issues/71)
*   Added `com.github.starnowski.jamolingo.core.operators.url.UrlParserContext` and `com.github.starnowski.jamolingo.core.operators.url.DefaultUrlParserContext` (including `Builder`) types [71](https://github.com/starnowski/jamolingo/issues/71)
*   Added `com.github.starnowski.jamolingo.core.operators.url.UrlParser` type for translating OData system query options in OData v4.01 evaluation order across `LIST`, `COUNT`, and `LIST_COUNT` modes [71](https://github.com/starnowski/jamolingo/issues/71)
*   Added `com.github.starnowski.jamolingo.core.operators.url.AutoNavigationLookupsStageBuilderConfig` and `com.github.starnowski.jamolingo.core.operators.url.DefaultAutoNavigationLookupsStageBuilderConfig` (including `Builder`) types for opt-in automatic navigation property lookup configuration (`select`, `filter`, `order`, `apply`, all defaulting to `false`) [71](https://github.com/starnowski/jamolingo/issues/71)
*   Added `getAutoNavigationLookupsStageBuilderConfig()` method to `com.github.starnowski.jamolingo.core.operators.url.UrlParserContext` and `com.github.starnowski.jamolingo.core.operators.url.DefaultUrlParserContext`, along with a 13-argument constructor and `withAutoNavigationLookupsStageBuilderConfig(AutoNavigationLookupsStageBuilderConfig)` builder method on `DefaultUrlParserContext` [71](https://github.com/starnowski/jamolingo/issues/71)

### Changed

#### Core Module
*   Enhanced `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser` and `$apply` parsers (`ODataApplyToMongoAggregationPipelineParser`, `ODataApplyToMongoAtlasSearchPipelineParser`, and `ApplyItemParser` implementations) to populate `getNestedOperatorResults()` in stage order [67](https://github.com/starnowski/jamolingo/issues/67)
*   Enhanced `com.github.starnowski.jamolingo.core.operators.apply.ConcatItemParser` to populate `getFacetOperatorResults()` on the `$facet` nested stage result keyed by facet branch name [69](https://github.com/starnowski/jamolingo/issues/69)
*   Updated `com.github.starnowski.jamolingo.core.operators.url.UrlParser` so automatic navigation property `$lookup`/`$unwind`/`$unset` stage generation is disabled by default and opt-in per operator via `UrlParserContext#getAutoNavigationLookupsStageBuilderConfig()` [71](https://github.com/starnowski/jamolingo/issues/71)

## [0.10.3] - 2026-12-08

### Added

#### Performance Module
*   Added `com.github.starnowski.jamolingo.perf.ExplainAnalyzeLookupResult` type (including nested `LookUpStageIndexAnalyzeResult` interface) [46](https://github.com/starnowski/jamolingo/issues/46)
*   Added `com.github.starnowski.jamolingo.perf.DefaultExplainAnalyzeLookupResult` type (including `Builder` and nested `DefaultLookUpStageIndexAnalyzeResult` type) [46](https://github.com/starnowski/jamolingo/issues/46)
*   Added `com.github.starnowski.jamolingo.perf.ExplainAnalyzeGraphLookupResult` type (including nested `GraphLookUpStageIndexAnalyzeResult` interface) [46](https://github.com/starnowski/jamolingo/issues/46)
*   Added `com.github.starnowski.jamolingo.perf.DefaultExplainAnalyzeGraphLookupResult` type (including `Builder` and nested `DefaultGraphLookUpStageIndexAnalyzeResult` type) [46](https://github.com/starnowski/jamolingo/issues/46)
*   Added `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory.IndexDefinitionSupplier` functional interface [46](https://github.com/starnowski/jamolingo/issues/46)
*   Added `getRawIndexDocuments()` method to `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult` [46](https://github.com/starnowski/jamolingo/issues/46)
*   Added `resolveLookUpIndexes(Document)` and `tryEnrichLookUpIndexesByIndexDefinitions(Document, IndexDefinitionSupplier)` methods to `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory` [46](https://github.com/starnowski/jamolingo/issues/46)
*   Added `resolveGraphLookUpIndexes(Document)` and `tryEnrichGraphLookUpIndexesByIndexDefinitions(Document, IndexDefinitionSupplier)` methods to `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory` [46](https://github.com/starnowski/jamolingo/issues/46)

#### JUnit 5 Mongo Extension Module
*   Added `indexName()` property to `com.github.starnowski.jamolingo.junit5.SearchIndex` [46](https://github.com/starnowski/jamolingo/issues/46)

### Changed

#### Performance Module
*   Enhanced `build(Document)` method in `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory` to populate raw index scan stage documents (`getRawIndexDocuments()`), support binary/UUID, `Date`, and multikey array bounds (`$elemMatch`), and deterministically resolve winning plans for wildcard indexes (`$**`) [46](https://github.com/starnowski/jamolingo/issues/46)

## [0.10.2] - 2026-11-24

### Added

#### Core Module
*   Added `com.github.starnowski.jamolingo.core.operators.NavigationPropertyExtractor` type [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added `com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty` type [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added `com.github.starnowski.jamolingo.core.utils.DefaultNavigationPropertyLookupContext` type [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added `com.github.starnowski.jamolingo.core.utils.NavigationPropertyLookupContext` type [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added `com.github.starnowski.jamolingo.core.utils.UsedNavigationPropertyLookupStagesBuilder` type [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added `com.github.starnowski.jamolingo.core.utils.UsedNavigationPropertyUnsetStagesBuilder` type [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added `getUsedNavigationProperties()` method to `com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult` [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added `getUsedNavigationProperties()` method to `com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitor` [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added `withDefaultApplyOperatorResult(DefaultApplyOperatorResult)` and `withUsedNavigationProperties(List<UsedNavigationProperty>)` methods to `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyOperatorResult.Builder` [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added new constructor for `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyOperatorResult` accepting `java.util.List<com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty>` [59](https://github.com/starnowski/jamolingo/issues/59)
*   Added support for navigation properties in `$filter`, `$orderby`, `$select`, `$expand`, and `$apply` operators [59](https://github.com/starnowski/jamolingo/issues/59)

## [0.10.1] - 2026-11-14

### Added

#### Core Module
*   Added `com.github.starnowski.jamolingo.core.operators.apply.ExpandItemParser` type [58](https://github.com/starnowski/jamolingo/issues/58)
*   Added support for `expand` transformation inside `$apply` system query option to MongoDB `$lookup` aggregation pipeline stages [58](https://github.com/starnowski/jamolingo/issues/58)
*   Added new constructors for `com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAggregationPipelineParser` accepting `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser` [58](https://github.com/starnowski/jamolingo/issues/58)

## [0.10.0] - 2026-11-09

### Added

#### Core Module
*   Added `com.github.starnowski.jamolingo.core.operators.apply.AggregateItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.ApplyItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.ApplyOperatorResult` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.ApplySearchToMongoPipelineParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.BottomTopItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.ComputeItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.ConcatItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyOperatorResult` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.FilterItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.GroupByItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.IdentityItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.JoinItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAggregationPipelineParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAtlasSearchPipelineParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.OrderByItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.SearchApplyItemContext` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.SearchItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.SkipItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added `com.github.starnowski.jamolingo.core.operators.apply.TopItemParser` type [42](https://github.com/starnowski/jamolingo/issues/42)
*   Added support for `$apply` option translation inside `$expand` operator to MongoDB `$lookup` aggregation pipeline stages [56](https://github.com/starnowski/jamolingo/issues/56)
*   Added `com.github.starnowski.jamolingo.core.operators.expand.CannotHandleExpandWithApplyByGraphLookupException` type [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added `com.github.starnowski.jamolingo.core.operators.expand.MissingPropertyExpandException` type [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added `com.github.starnowski.jamolingo.core.operators.expand.MissingNavigationPropertyExpandException` type [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added `com.github.starnowski.jamolingo.core.operators.expand.SearchNotEnabledForNavigationPathExpandException` type [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added `com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser` type [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added `com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchMetaParser` type [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added `isIgnoreGloballyMissingNavigationProperty()`, `getIgnoreForSpecificExpandElementMissingNavigationProperty()`, `isIgnoreGloballyMissingProperty()`, `getIgnoreForSpecificExpandElementMissingProperty()`, `getGlobalSearchParser()`, `getNavigationPropertySearchParsers()`, `getEdmTablesToSearchParsers()`, `getGlobalApplySearchParser()`, `getNavigationPropertyApplySearchParsers()`, `getEdmTablesToApplySearchParsers()`, `getGlobalLookupSearchParser()`, `getNavigationPropertyLookupSearchParsers()`, and `getEdmTablesToLookupSearchParsers()` methods to `com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext` [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added `withIgnoreGloballyMissingNavigationProperty(boolean)`, `withIgnoreForSpecificExpandElementMissingNavigationProperty(Set<String>)`, `withIgnoreGloballyMissingProperty(boolean)`, `withIgnoreForSpecificExpandElementMissingProperty(Set<String>)`, `withGlobalSearchParser(ODataSearchToMongoAtlasSearchParser)`, `withNavigationPropertySearchParsers(Map<String, ODataSearchToMongoAtlasSearchParser>)`, `withEdmTablesToSearchParsers(Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchParser>)`, `withGlobalApplySearchParser(ApplySearchToMongoPipelineParser)`, `withNavigationPropertyApplySearchParsers(Map<String, ApplySearchToMongoPipelineParser>)`, `withEdmTablesToApplySearchParsers(Map<KeyValue<String, String>, ApplySearchToMongoPipelineParser>)`, `withGlobalLookupSearchParser(ODataSearchToMongoAtlasSearchLookupParser)`, `withNavigationPropertyLookupSearchParsers(Map<String, ODataSearchToMongoAtlasSearchLookupParser>)`, and `withEdmTablesToLookupSearchParsers(Map<KeyValue<String, String>, ODataSearchToMongoAtlasSearchLookupParser>)` methods to `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.Builder` [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added new constructors for `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext` [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added new constructors for `com.github.starnowski.jamolingo.core.operators.apply.ODataApplyToMongoAtlasSearchPipelineParser` accepting `com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser` [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added `withUsedMongoDocumentProperties(List<String>)`, `withWrittenMongoDocumentProperties(List<String>)`, `withAddedMongoDocumentProperties(List<String>)`, `withRemovedMongoDocumentProperties(List<String>)`, and `withDocumentShapeRedefined(boolean)` methods to `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyOperatorResult.Builder` [54](https://github.com/starnowski/jamolingo/issues/54)
*   Added support for `$search` option translation inside `$expand` operator (including nested `$apply/search(...)`) [54](https://github.com/starnowski/jamolingo/issues/54)

#### JUnit 5 Mongo Extension Module
*   Added `com.github.starnowski.jamolingo.junit5.AtlasSearchIndex` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.AtlasSearchIndexDocumentCountSyncValidationStrategy` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.AtlasSearchIndexKey` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.AtlasSearchIndexReadinessSyncValidationStrategy` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.AtlasSearchIndexSyncValidationStrategy` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.AtlasSearchIndexValidation` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.AtlasSearchIndexValidationConfig` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.AtlasSearchIndexValidationContext` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.AtlasSearchIndexValuesSyncValidationStrategy` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.Awaiter` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.CachedAtlasSearchIndexDefinition` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `com.github.starnowski.jamolingo.junit5.SearchIndex` type [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added `atlasSearchIndexes()` and `indexes()` properties to `com.github.starnowski.jamolingo.junit5.MongoSetup` [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added new constructors for `com.github.starnowski.jamolingo.junit5.AbstractMongoDataLoaderExtension` accepting cached search index definitions and validation configuration [45](https://github.com/starnowski/jamolingo/issues/45)
*   Added support for loading an array of BSON documents from a single file in `com.github.starnowski.jamolingo.junit5.AbstractMongoDataLoaderExtension` [45](https://github.com/starnowski/jamolingo/issues/45)

### Changed

#### Core Module
*   Changed constructor signature of `com.github.starnowski.jamolingo.core.operators.apply.DefaultApplyOperatorResult` to include used, written, added, and removed MongoDB document properties and document shape redefinition flag [54](https://github.com/starnowski/jamolingo/issues/54)

#### JUnit 5 Mongo Extension Module
*   Changed `mongoDocuments()` property in `com.github.starnowski.jamolingo.junit5.MongoSetup` to have an empty array default value [54](https://github.com/starnowski/jamolingo/issues/54)

## [0.9.1] - 2026-08-12

### Added

#### Core Module
*   Added `getRootEdmEntityTypeName()` method to `com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext` [51](https://github.com/starnowski/jamolingo/issues/51)
*   Added `getRootEdmMongoContextFacade()` method to `com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext` [51](https://github.com/starnowski/jamolingo/issues/51)
*   Added `withRootEdmEntityTypeName(String)`, `withRootEdmMongoContextFacade(EdmMongoContextFacade)`, and `withThrowExceptionOnExpandLevelsExceeded(boolean)` methods to `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext.Builder` [51](https://github.com/starnowski/jamolingo/issues/51)
*   Added new constructors for `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext` [51](https://github.com/starnowski/jamolingo/issues/51)

### Changed

#### Core Module
*   Changed return type of `getEDMTypeMapping()` method in `com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext` from `java.util.Map<java.lang.String, com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver>` to `java.util.Map<java.lang.String, com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade>` [51](https://github.com/starnowski/jamolingo/issues/51)

## [0.9.0] - 2026-08-04

### Changed

*   Updated minimum Java version requirement from Java 8 to Java 17 [49](https://github.com/starnowski/jamolingo/issues/49)

### Added

#### Core Module
*   Added `rootMongoPath` property to `com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade` to provide access to the root MongoDB path. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `rootMongoPath` property to `com.github.starnowski.jamolingo.core.operators.select.SelectOperatorResult` to retrieve the root path applied to the selection. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `database` property to `com.github.starnowski.jamolingo.core.mapping.EntityMapping` to support specifying the MongoDB database name. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `database` property to `com.github.starnowski.jamolingo.core.mapping.NavigationMapping` to support cross-database joins in OData navigation properties. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `isUseLookupForLevelGreaterThanOne()` property to `com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext` interface to configure whether `$lookup` should be used instead of `$graphLookup` for levels greater than 1. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `useLookupForLevelGreaterThanOne` support to `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser.DefaultExpandParserContext` and its builder. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added support for `$expand` operator translation to MongoDB `$lookup` or `$graphLookup` aggregation stages. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `com.github.starnowski.jamolingo.core.operators.expand.ODataExpandToMongoAggregationPipelineParser` class for parsing OData expand options. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `maxAllowedNestedExpandLevel` property to `com.github.starnowski.jamolingo.core.operators.expand.ExpandParserContext` to configure limits for explicit nested `$expand` operations. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `com.github.starnowski.jamolingo.core.operators.expand.ExpandException` as a base exception for `$expand` operator parsing errors. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `com.github.starnowski.jamolingo.core.operators.expand.ExpandLevelExceededException` to signal when the `$expand` `$levels` option limit is exceeded. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `com.github.starnowski.jamolingo.core.operators.expand.NestedExpandLevelExceededException` to signal when the nested `$expand` limit is exceeded. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `parseQueryObject` methods to `com.github.starnowski.jamolingo.core.operators.filter.ODataFilterToMongoMatchParser` for parsing filters into standalone `Bson` query objects. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `com.github.starnowski.jamolingo.core.operators.filter.FilterOperatorQueryObjectResult` to encapsulate query object parsing results. ([#35](https://github.com/starnowski/jamolingo/issues/35))
*   Added `com.github.starnowski.jamolingo.core.operators.select.SelectOperatorOptionsForMapOperator` to support `$select` operations inside array mapping contexts. ([#35](https://github.com/starnowski/jamolingo/issues/35))

### Changed

#### Core Module
*   Updated `com.github.starnowski.jamolingo.core.mapping.ODataMongoMappingFactory` to automatically map OData Schema namespaces to MongoDB database names. ([#35](https://github.com/starnowski/jamolingo/issues/35))

## [0.8.1] - 2026-03-19

### Added

#### Performance Module
*   Added `SEARCH` representation to `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation` to identify MongoDB Atlas Search index usage. ([#25](https://github.com/starnowski/jamolingo/issues/25))
*   Added experimental support for extracting the `$search` stage from MongoDB explain outputs in `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory`. ([#25](https://github.com/starnowski/jamolingo/issues/25))

## [0.8.0] - 2026-03-16

### Added

#### Core Module
*   Added support for `$search` operator translation to MongoDB Atlas Search aggregation stages. ([#37](https://github.com/starnowski/jamolingo/issues/37))
*   `com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser` class for parsing OData search options. ([#37](https://github.com/starnowski/jamolingo/issues/37))
*   `com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions` and `DefaultODataSearchToMongoAtlasSearchOptions` for search configuration. ([#37](https://github.com/starnowski/jamolingo/issues/37))
*   Support for search score filtering using `$set` and `$match` stages with configurable field names. ([#37](https://github.com/starnowski/jamolingo/issues/37))
*   `com.github.starnowski.jamolingo.core.operators.search.SearchOperatorResult` and `SearchOperatorResultForAtlasSearch` interfaces. ([#37](https://github.com/starnowski/jamolingo/issues/37))

### Changed

## [0.7.0] - 2026-03-06

### Added

#### Core Module
*   `/query-index-check` endpoint in demo applications (`spring-boot-webapp` and `quarkus-webapp`) for validating index usage in OData queries. ([#31](https://github.com/starnowski/jamolingo/issues/31))

#### JUnit 5 Mongo Extension Module
*   `junit5-mongo-extension-parent` module to manage specialized JUnit 5 extensions. ([#31](https://github.com/starnowski/jamolingo/issues/31))
*   `com.github.starnowski.jamolingo.junit5.AbstractMongoDataLoaderExtension` base class for JUnit 5 data loader extensions. ([#31](https://github.com/starnowski/jamolingo/issues/31))
*   `junit5-mongo-extension-spring` module providing `com.github.starnowski.jamolingo.junit5.SpringMongoDataLoaderExtension` for Spring and Spring Boot applications. ([#31](https://github.com/starnowski/jamolingo/issues/31))

#### Demos Module
*   `demos` module containing `spring-boot-webapp` and `quarkus-webapp` demonstration applications. ([#31](https://github.com/starnowski/jamolingo/issues/31))

#### Administrative
*   Changed project license from CC0 1.0 Universal to Apache License 2.0. ([#31](https://github.com/starnowski/jamolingo/issues/31))

### Changed

#### Core Module
*   Refactored `com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitor` to make regex matching for `contains`, `startswith`, and `endswith` functions case-sensitive by default, aligning with the OData specification. ([#31](https://github.com/starnowski/jamolingo/issues/31))

#### JUnit 5 Mongo Extension Module
*   Renamed `junit5-mongo-extension` module to `junit5-mongo-extension-quarkus` and moved it under the `junit5-mongo-extension-parent` multi-module structure. ([#31](https://github.com/starnowski/jamolingo/issues/31))
*   Refactored `com.github.starnowski.jamolingo.junit5.QuarkusMongoDataLoaderExtension` to extend the new `AbstractMongoDataLoaderExtension` base class. ([#31](https://github.com/starnowski/jamolingo/issues/31))

## [0.6.0] - 2026-03-04

### Added

#### Core Module
*   `com.github.starnowski.jamolingo.core.operators.filter.LiteralToBsonConverter` interface for custom OData literal to BSON conversion. ([#24](https://github.com/starnowski/jamolingo/issues/24))
*   `com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitorCommonContext` interface to provide shared context to the filter visitor. ([#24](https://github.com/starnowski/jamolingo/issues/24))
*   `com.github.starnowski.jamolingo.core.operators.filter.DefaultODataToBsonConverter` class providing default BSON conversion logic. ([#24](https://github.com/starnowski/jamolingo/issues/24))
*   `com.github.starnowski.jamolingo.core.operators.filter.DefaultLiteralToBsonConverter` class providing default literal conversion logic. ([#24](https://github.com/starnowski/jamolingo/issues/24))
*   `com.github.starnowski.jamolingo.core.operators.filter.DefaultMongoFilterVisitorCommonContext` class with builder support for easy context configuration. ([#24](https://github.com/starnowski/jamolingo/issues/24))

### Changed

#### Core Module
*   `com.github.starnowski.jamolingo.core.operators.filter.ODataToBsonConverter` converted from class to interface with updated `toBsonValue` method signature. ([#24](https://github.com/starnowski/jamolingo/issues/24))
*   Modified `com.github.starnowski.jamolingo.core.operators.filter.ODataFilterToMongoMatchParser` to remove `org.apache.olingo.commons.api.edm.Edm` parameter from all `parse` methods and added support for `MongoFilterVisitorCommonContext`. ([#24](https://github.com/starnowski/jamolingo/issues/24))
*   Refactored `com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitor` to use `MongoFilterVisitorCommonContext` instead of direct `Edm` dependency and hardcoded conversion logic. ([#24](https://github.com/starnowski/jamolingo/issues/24))
*   Updated project URL in `pom.xml` to `https://github.com/starnowski/jamolingo`. ([#28](https://github.com/starnowski/jamolingo/issues/28))

## [0.5.1] - 2026-03-03

### Added

#### Core Module
*   `com.github.starnowski.jamolingo.core.operators.count.CountOperatorResult` ([#28](https://github.com/starnowski/jamolingo/issues/28))
*   `com.github.starnowski.jamolingo.core.operators.count.OdataCountToMongoCountParser` ([#28](https://github.com/starnowski/jamolingo/issues/28))

## [0.5.0] - 2026-03-01
 
### Added

#### Core Module
*   Added support for `$filter` operator translation to MongoDB `$match` stage ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   Added support for OData comparison operators: `eq`, `ne`, `gt`, `ge`, `lt`, `le`, `in` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   Added support for OData logical operators: `and`, `or`, `not` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   Added support for OData collection operators: `any()`, `all()` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   Added support for OData string functions: `tolower`, `toupper`, `trim`, `contains`, `startswith`, `endswith`, `length` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   Added support for OData math functions: `floor`, `ceiling`, `round` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   Added support for OData date and time functions: `year`, `month`, `day`, `hour`, `minute`, `second` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   `com.github.starnowski.jamolingo.core.operators.filter.FilterOperatorResult` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   `com.github.starnowski.jamolingo.core.operators.filter.ODataFilterToMongoMatchParser` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   `com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   Added support for MongoDB field renaming and wrapper objects in filter mappings ([#17](https://github.com/starnowski/jamolingo/issues/17))

#### Compatibility Driver 5.x Module
*   Added integration tests for OData `$filter` operators ([#17](https://github.com/starnowski/jamolingo/issues/17))

### Changed

#### Core Module
*   Updated `com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade` to implement `com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver` ([#17](https://github.com/starnowski/jamolingo/issues/17))
*   Added `resolveMongoPathForEDMPath(String edmPath)` method to `com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade` ([#17](https://github.com/starnowski/jamolingo/issues/17))

## [0.4.1] - 2026-01-26

### Added

*   Added support for 2d and 2dsphere indexes in `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory` ([#18](https://github.com/starnowski/jamolingo/issues/18))
*   Added support for range filtering in `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory` ([#18](https://github.com/starnowski/jamolingo/issues/18))


## [0.4.0] - 2026-01-24

### Added

#### Perf Module
*   `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult` ([#13](https://github.com/starnowski/jamolingo/issues/13))
*   `com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory` ([#13](https://github.com/starnowski/jamolingo/issues/13))

## [0.3.0] - 2026-01-21

### Changed

#### Core Module
*   Moved `com.github.starnowski.jamolingo.context.EdmMongoContextFacade` to `com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.DefaultEdmMongoContextFacade` to `com.github.starnowski.jamolingo.core.api.DefaultEdmMongoContextFacade` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.DefaultEdmPathContextSearch` to `com.github.starnowski.jamolingo.core.context.DefaultEdmPathContextSearch` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.DefaultEntityPropertiesMongoPathContext` to `com.github.starnowski.jamolingo.core.context.DefaultEntityPropertiesMongoPathContext` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.EdmPathContextSearch` to `com.github.starnowski.jamolingo.core.context.EdmPathContextSearch` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.EntityPropertiesMongoPathContext` to `com.github.starnowski.jamolingo.core.context.EntityPropertiesMongoPathContext` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.EntityPropertiesMongoPathContextBuilder` to `com.github.starnowski.jamolingo.core.context.EntityPropertiesMongoPathContextBuilder` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.MongoPathEntry` to `com.github.starnowski.jamolingo.core.context.MongoPathEntry` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.MongoPathResolution` to `com.github.starnowski.jamolingo.core.context.MongoPathResolution` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.EntityMapping` to `com.github.starnowski.jamolingo.core.mapping.EntityMapping` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.ODataMongoMapping` to `com.github.starnowski.jamolingo.core.mapping.ODataMongoMapping` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.ODataMongoMappingFactory` to `com.github.starnowski.jamolingo.core.mapping.ODataMongoMappingFactory` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.PropertyMapping` to `com.github.starnowski.jamolingo.core.mapping.PropertyMapping` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.CircularReferenceMapping` to `com.github.starnowski.jamolingo.core.mapping.CircularReferenceMapping` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.CircularReferenceMappingRecord` to `com.github.starnowski.jamolingo.core.mapping.CircularReferenceMappingRecord` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.CircularStrategy` to `com.github.starnowski.jamolingo.core.mapping.CircularStrategy` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.orderby.OdataOrderByToMongoSortParser` to `com.github.starnowski.jamolingo.core.operators.orderby.OdataOrderByToMongoSortParser` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.orderby.OrderByOperatorResult` to `com.github.starnowski.jamolingo.core.operators.orderby.OrderByOperatorResult` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.select.OdataSelectToMongoProjectParser` to `com.github.starnowski.jamolingo.core.operators.select.OdataSelectToMongoProjectParser` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.select.SelectOperatorResult` to `com.github.starnowski.jamolingo.core.operators.select.SelectOperatorResult` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.select.OlingoOperatorResult` to `com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.skip.OdataSkipToMongoSkipParser` to `com.github.starnowski.jamolingo.core.operators.skip.OdataSkipToMongoSkipParser` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.skip.SkipOperatorResult` to `com.github.starnowski.jamolingo.core.operators.skip.SkipOperatorResult` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.top.OdataTopToMongoLimitParser` to `com.github.starnowski.jamolingo.core.operators.top.OdataTopToMongoLimitParser` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.top.TopOperatorResult` to `com.github.starnowski.jamolingo.core.operators.top.TopOperatorResult` ([#14](https://github.com/starnowski/jamolingo/issues/14))
*   Moved `com.github.starnowski.jamolingo.context.Constants` to `com.github.starnowski.jamolingo.core.utils.Constants` ([#14](https://github.com/starnowski/jamolingo/issues/14))

## [0.2.0] - 2026-01-20

### Added

#### Core Module
*   `com.github.starnowski.jamolingo.orderby.OdataOrderByToMongoSortParser` ([#11](https://github.com/starnowski/jamolingo/issues/11))
*   `com.github.starnowski.jamolingo.orderby.OrderByOperatorResult` ([#11](https://github.com/starnowski/jamolingo/issues/11))
*   `com.github.starnowski.jamolingo.skip.OdataSkipToMongoSkipParser` ([#9](https://github.com/starnowski/jamolingo/issues/9))
*   `com.github.starnowski.jamolingo.skip.SkipOperatorResult` ([#9](https://github.com/starnowski/jamolingo/issues/9))
*   `com.github.starnowski.jamolingo.top.OdataTopToMongoLimitParser` ([#7](https://github.com/starnowski/jamolingo/issues/7))
*   `com.github.starnowski.jamolingo.top.TopOperatorResult` ([#7](https://github.com/starnowski/jamolingo/issues/7))

## [0.1.0] - 2026-01-18

### Added

#### Core Module
*   `com.github.starnowski.jamolingo.context.CircularReferenceMapping` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.CircularReferenceMappingRecord` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.CircularStrategy` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.Constants` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.DefaultEdmMongoContextFacade` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.DefaultEdmPathContextSearch` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.DefaultEntityPropertiesMongoPathContext` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.EdmMongoContextFacade` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.EdmPathContextSearch` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.EntityMapping` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.EntityPropertiesMongoPathContext` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.EntityPropertiesMongoPathContextBuilder` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.MongoPathEntry` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.MongoPathResolution` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.ODataMongoMapping` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.ODataMongoMappingFactory` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.context.PropertyMapping` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.select.OdataSelectToMongoProjectParser` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.select.OlingoOperatorResult` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.select.SelectOperatorResult` ([#1](https://github.com/starnowski/jamolingo/issues/1))

#### Common JSON Module
*   `com.github.starnowski.jamolingo.common.json.JSONOverrideHelper` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.common.json.PatchHelper` ([#1](https://github.com/starnowski/jamolingo/issues/1))

#### JUnit 5 Mongo Extension
*   `com.github.starnowski.jamolingo.junit5.MongoCollectionKey` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.junit5.MongoDocument` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.junit5.MongoSetup` ([#1](https://github.com/starnowski/jamolingo/issues/1))
*   `com.github.starnowski.jamolingo.junit5.QuarkusMongoDataLoaderExtension` ([#1](https://github.com/starnowski/jamolingo/issues/1))
