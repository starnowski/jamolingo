# Jamolingo - Performance Module

The `perf` module provides tools and utilities for analyzing and verifying the performance of MongoDB queries. It primarily focuses on parsing and interpreting MongoDB `explain` results to ensure that queries are executed efficiently (e.g., using indexes).

## Key Components

### ExplainAnalyzeResultFactory

The `ExplainAnalyzeResultFactory` is responsible for parsing the `Document` returned by a MongoDB `explain()` command and creating analysis result objects:
*   `build(Document)` — parses standard query plans (handling both top-level and `$cursor` stages, wildcard indexes with deterministic plan selection, multikey array bounds, binary/UUID values, `Date` values, and Atlas Search `$search` stages) into an `ExplainAnalyzeResult`.
*   `resolveLookUpIndexes(Document)` — analyzes `$lookup` stages in pipeline execution order (both SBE `EQ_LOOKUP` stages and classic-engine `$lookup` stages).
*   `tryEnrichLookUpIndexesByIndexDefinitions(Document, IndexDefinitionSupplier)` — resolves `$lookup` stages and statically enriches unresolved classic `$lookup` stages (such as `QUERY_PLANNER` explain outputs without runtime stats) using collection index definitions.
*   `resolveGraphLookUpIndexes(Document)` — analyzes `$graphLookup` stages (both top-level and nested inside `$lookup` sub-pipelines) in execution order.
*   `tryEnrichGraphLookUpIndexesByIndexDefinitions(Document, IndexDefinitionSupplier)` — resolves `$graphLookup` stages and statically enriches unresolved stages against `connectToField` using collection index definitions.

### ExplainAnalyzeResult

An interface that provides a simplified view of the query's execution plan.

**Key Features:**
*   **Index Usage:** Identify if the query resulted in an `IXSCAN`, `COLLSCAN`, a `FETCH` with an underlying index scan (`FETCH_IXSCAN`), or a `SEARCH` stage (Atlas Search).
*   **Raw Index Documents:** `getRawIndexDocuments()` exposes the set of raw index scan stage documents (e.g., `IXSCAN` stages) extracted from the execution plan.
*   **Index Match Stages (Experimental):** Attempts to reverse-engineer the `$match` stages equivalent to the index bounds used in the query, including support for binary/UUID values, `Date` values, multikey array bounds (`$elemMatch`), and wildcard indexes (`$**`). For Atlas Search queries, it extracts the `$search` stage itself.
*   **Resolution Exceptions (Experimental):** Provides access to any exceptions that occurred during the experimental resolution of index match stages.

### ExplainAnalyzeLookupResult & DefaultExplainAnalyzeLookupResult

Represents the index analysis of `$lookup` aggregation stages (`getLookUpStagesIndexAnalyzeResults()`). Each `LookUpStageIndexAnalyzeResult` entry exposes `indexValue`, `foreignCollection`, `localField`, `foreignField`, `asField`, `strategy`, and `indexName`.

*   **SBE (`explainVersion: "2"`):** Resolves `EQ_LOOKUP` stages (including chained and `$cursor`-nested lookups) directly from `ExplainVerbosity.QUERY_PLANNER` or `ExplainVerbosity.EXECUTION_STATS` (`IndexedLoopJoin` / `DynamicIndexedLoopJoin` -> `FETCH_IXSCAN`; `HashJoin` / `NestedLoopJoin` -> `COLLSCAN`).
*   **Classic Engine (`explainVersion: "1"`):** For `$lookup` stages with nested sub-`pipeline`, `let`, or absorbed `$unwind`, MongoDB omits lookup index metadata under `QUERY_PLANNER`. Use `ExplainVerbosity.EXECUTION_STATS` to read runtime `indexesUsed` and `collectionScans`, or use `tryEnrichLookUpIndexesByIndexDefinitions(...)` with an `IndexDefinitionSupplier` (backed by `listIndexes()`) to statically enrich `QUERY_PLANNER` outputs.

### ExplainAnalyzeGraphLookupResult & DefaultExplainAnalyzeGraphLookupResult

Represents the index analysis of `$graphLookup` aggregation stages (`getGraphLookUpStagesIndexAnalyzeResults()`), covering both top-level `$graphLookup` stages and `$graphLookup` stages nested inside `$lookup` sub-pipelines. Each `GraphLookUpStageIndexAnalyzeResult` entry exposes `indexValue`, `foreignCollection`, `startWith`, `connectFromField`, `connectToField`, `asField`, `maxDepth`, `depthField`, and `indexName`.

*   **MongoDB 6.0 Note:** In MongoDB 6.0, `$graphLookup` always runs in the classic engine and does not emit `indexesUsed` or `collectionScans` even under `ExplainVerbosity.EXECUTION_STATS`. `resolveGraphLookUpIndexes(Document)` extracts stage metadata (and reads runtime stats if present on newer MongoDB versions), while `tryEnrichGraphLookUpIndexesByIndexDefinitions(Document, IndexDefinitionSupplier)` statically validates collection index definitions against each stage's `connectToField` (supporting ascending, descending, compound leading-key, and hashed indexes, while rejecting partial or non-equality indexes).

## Atlas Search Support

The `perf` module includes support for analyzing queries that utilize MongoDB Atlas Search via the `$search` stage. The `ExplainAnalyzeResultFactory` can detect when an Atlas Search index is being used and represent it as `SEARCH` in the result's index value.

## Usage Examples

### Standard Query Explain Analysis

```java
import com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult;
import com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory;
import org.bson.Document;

// 1. Execute an explain command in MongoDB
Document explainOutput = collection.find(query).explain();

// 2. Use the factory to parse the result
ExplainAnalyzeResultFactory factory = new ExplainAnalyzeResultFactory();
ExplainAnalyzeResult result = factory.build(explainOutput);

// 3. Verify index usage
if (result.getIndexValue() == ExplainAnalyzeResult.IndexValueRepresentation.IXSCAN) {
    // Query is covered by an index
}
```

### `$lookup` and `$graphLookup` Index Analysis with Static Enrichment

```java
import com.github.starnowski.jamolingo.perf.ExplainAnalyzeGraphLookupResult;
import com.github.starnowski.jamolingo.perf.ExplainAnalyzeLookupResult;
import com.github.starnowski.jamolingo.perf.ExplainAnalyzeResultFactory;
import com.mongodb.ExplainVerbosity;
import org.bson.Document;

ExplainAnalyzeResultFactory factory = new ExplainAnalyzeResultFactory();

// Resolve $lookup indexes directly (EXECUTION_STATS recommended for classic/nested $lookup)
Document lookupExplain = collection.aggregate(lookupPipeline).explain(ExplainVerbosity.EXECUTION_STATS);
ExplainAnalyzeLookupResult lookupResult = factory.resolveLookUpIndexes(lookupExplain);

// Static enrichment via IndexDefinitionSupplier (useful for QUERY_PLANNER and MongoDB 6.0 $graphLookup)
ExplainAnalyzeResultFactory.IndexDefinitionSupplier indexSupplier =
    (database, foreignCollection, foreignField) -> {
      for (Document indexDoc : mongoClient.getDatabase(database).getCollection(foreignCollection).listIndexes()) {
        Document key = indexDoc.get("key", Document.class);
        if (key != null && !key.isEmpty() && foreignField.equals(key.keySet().iterator().next())) {
          return indexDoc;
        }
      }
      return null;
    };

Document graphExplain = collection.aggregate(graphPipeline).explain(ExplainVerbosity.QUERY_PLANNER);
ExplainAnalyzeGraphLookupResult graphResult =
    factory.tryEnrichGraphLookUpIndexesByIndexDefinitions(graphExplain, indexSupplier);
```

## Experimental Features

The following methods in `ExplainAnalyzeResult` are currently considered **experimental**:
*   `getIndexMatchStages()`
*   `getResolutionIndexMatchStagesException()`

Their behavior, accuracy, and API signature may change in future releases as we refine the logic for resolving complex index bounds back into OData-compatible match stages.
