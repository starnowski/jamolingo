package com.github.starnowski.jamolingo.perf;

import static com.github.starnowski.jamolingo.perf.ExplainAnalyzeResult.IndexValueRepresentation.*;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.bson.*;
import org.bson.conversions.Bson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Factory for creating {@link ExplainAnalyzeResult}, {@link ExplainAnalyzeLookupResult}, and {@link
 * ExplainAnalyzeGraphLookupResult} instances from MongoDB explain outputs, including optional
 * static index enrichment via {@link IndexDefinitionSupplier}.
 */
public class ExplainAnalyzeResultFactory {

  /** Constructs a new ExplainAnalyzeResultFactory. */
  public ExplainAnalyzeResultFactory() {}

  private static final Logger logger = LoggerFactory.getLogger(ExplainAnalyzeResultFactory.class);

  private static final Pattern MIN_INFINITY_BOUND_PATTERN =
      Pattern.compile("^[\\[(]\\s*(?:-inf(?:\\.0)?|-Infinity)(?=\\s*,)");

  private static final Pattern MAX_INFINITY_BOUND_PATTERN =
      Pattern.compile("(?<=,)\\s*(?:\\+?inf(?:\\.0)?|\\+?Infinity)\\s*[\\])]$");

  private static final List<Bson> MATCH_2DSPHERE_STage = null;

  /**
   * Builds an {@link ExplainAnalyzeResult} from the provided MongoDB explain document across
   * MongoDB 6, 7, and 8+ formats. Supports standard query plans (including deterministic plan
   * resolution for wildcard indexes, multikey array bounds, infinity bounds in both -inf.0/inf.0
   * and -inf/inf formats, binary/UUID, and date values) and Atlas Search ($search stage),
   * extracting index usage, derived index match stages, and normalized raw index scan stage
   * documents (with volatile stage-level namespace metadata such as nss stripped without mutating
   * the input document).
   *
   * @param explain the MongoDB explain document
   * @return the explain analyze result, or null if the query planner or winning plan info is
   *     missing
   */
  public ExplainAnalyzeResult build(Document explain) {
    // Navigate to winning plan
    Document queryPlanner = (Document) explain.get("queryPlanner");

    if (queryPlanner == null) {
      try {
        // Extracting query plan for $cursor
        queryPlanner =
            (Document)
                Optional.ofNullable(explain.get("stages"))
                    .filter(stages -> stages instanceof List)
                    .map(stages -> (List) stages)
                    .orElse(List.of())
                    .stream()
                    .filter(i -> i instanceof Document)
                    .filter(i -> ((Document) i).containsKey("$cursor"))
                    .findFirst()
                    .map(c -> ((Document) c).get("$cursor"))
                    .or(Document::new)
                    .map(c -> ((Document) c).get("queryPlanner"))
                    .orElse(null);
      } catch (Exception ex) {
        logger.debug("Resolving query plan", ex);
      }
    }

    if (queryPlanner == null) {
      try {
        // Extracting query plan for $search
        Document searchStage =
            Optional.ofNullable((Document) explain.get("command")).stream()
                .map(c -> c.get("pipeline"))
                .filter(p -> p instanceof List<?>)
                .flatMap(p -> ((List<?>) p).stream())
                .findFirst()
                .filter(o -> o instanceof Document)
                .map(o -> (Document) o)
                .filter(i -> i.containsKey("$search"))
                .orElse(null);
        if (searchStage != null) {
          logger.debug("Atlas Search index used ($search stage).");
          return new DefaultExplainAnalyzeResult(SEARCH, List.of(searchStage));
        }
      } catch (Exception ex) {
        logger.debug("Resolving search query plan", ex);
      }
    }

    if (queryPlanner == null) {
      logger.debug("No query planner info found in explain output.");
      return null;
    }

    Document winningPlan = resolveWinningPlan(queryPlanner);
    if (winningPlan == null) {
      logger.debug("No winning plan found in explain output.");
      return null;
    }
    String stage = winningPlan.getString("stage");

    logger.debug("Winning plan stage: {}", stage);

    // Check index usage
    if ("IXSCAN".equals(stage)) {
      logger.debug("Pure index scan (covered aggregation).");
      return new DefaultExplainAnalyzeResult(
          IXSCAN,
          resolveMatchingStages(
              (Document) winningPlan.get("inputStage"),
              (Document) winningPlan.get("filter"),
              false),
          null,
          returnSetOrNull((Document) winningPlan.get("inputStage")));
    } else if ("FETCH".equals(stage)) {
      Document inputStage = (Document) winningPlan.get("inputStage");
      if (inputStage != null && "IXSCAN".equals(inputStage.getString("stage"))) {
        logger.debug("Index scan with fetch (aggregation not covered, but index is used).");
        return new DefaultExplainAnalyzeResult(
            FETCH_IXSCAN,
            resolveMatchingStages(inputStage, (Document) winningPlan.get("filter"), false),
            null,
            returnSetOrNull(inputStage));
      }
      if (inputStage != null && "OR".equals(inputStage.getString("stage"))) {
        return tryToResolveKnowStage(winningPlan, true);
      }
      return new DefaultExplainAnalyzeResult(FETCH);
    } else if ("COLLSCAN".equals(stage)) {
      logger.debug("Collection scan (no index used in aggregation).");
      return new DefaultExplainAnalyzeResult(COLLSCAN);
    } else {
      logger.debug("Other plan stage: {}", stage);
    }
    return tryToResolveKnowStage(winningPlan);
  }

  private Set<Bson> returnSetOrNull(Bson bson) {
    return bson == null ? null : Set.of(normalizeRawIndexDocument(bson));
  }

  private Bson normalizeRawIndexDocument(Bson bson) {
    if (bson instanceof Document) {
      Document doc = (Document) bson;
      if (doc.containsKey("nss")) {
        Document copy = new Document(doc);
        copy.remove("nss");
        return copy;
      }
    }
    return bson;
  }

  private Document resolveWinningPlan(Document queryPlanner) {
    Document winningPlan = queryPlanner.get("winningPlan", Document.class);
    if (winningPlan == null) {
      return null;
    }
    Document winningIxscan = findSingleIxscanStage(winningPlan);
    if (!isWildcardIndexScan(winningIxscan)) {
      return winningPlan;
    }
    Object rejectedPlansObj = queryPlanner.get("rejectedPlans");
    if (!(rejectedPlansObj instanceof List<?>)) {
      return winningPlan;
    }
    List<?> rejectedPlans = (List<?>) rejectedPlansObj;
    if (rejectedPlans.isEmpty()) {
      return winningPlan;
    }
    String winningIndexName = winningIxscan.getString("indexName");
    String winningTopStage = winningPlan.getString("stage");
    Document selectedPlan = winningPlan;
    String selectedSortKey = buildWildcardIxscanSortKey(winningIxscan);

    for (Object rejectedObj : rejectedPlans) {
      if (rejectedObj instanceof Document) {
        Document rejectedPlan = (Document) rejectedObj;
        if (!Objects.equals(winningTopStage, rejectedPlan.getString("stage"))) {
          continue;
        }
        Document rejectedIxscan = findSingleIxscanStage(rejectedPlan);
        if (isWildcardIndexScan(rejectedIxscan)
            && Objects.equals(winningIndexName, rejectedIxscan.getString("indexName"))) {
          String candidateSortKey = buildWildcardIxscanSortKey(rejectedIxscan);
          if (candidateSortKey.compareTo(selectedSortKey) < 0) {
            selectedPlan = rejectedPlan;
            selectedSortKey = candidateSortKey;
          }
        }
      }
    }
    return selectedPlan;
  }

  private Document findSingleIxscanStage(Document plan) {
    if (plan == null) {
      return null;
    }
    String stage = plan.getString("stage");
    if ("IXSCAN".equals(stage)) {
      return plan;
    }
    if (plan.containsKey("inputStage")) {
      Object inputStage = plan.get("inputStage");
      if (inputStage instanceof Document) {
        return findSingleIxscanStage((Document) inputStage);
      }
    }
    return null;
  }

  private boolean isWildcardIndexScan(Document ixscanStage) {
    if (ixscanStage == null) {
      return false;
    }
    Document keyPattern = ixscanStage.get("keyPattern", Document.class);
    if (keyPattern != null && keyPattern.containsKey("$_path")) {
      return true;
    }
    Document indexBounds = ixscanStage.get("indexBounds", Document.class);
    return indexBounds != null && indexBounds.containsKey("$_path");
  }

  private String buildWildcardIxscanSortKey(Document ixscanStage) {
    Document keyPattern = ixscanStage.get("keyPattern", Document.class);
    String keys = "";
    if (keyPattern != null) {
      keys =
          keyPattern.keySet().stream()
              .filter(k -> !k.startsWith("$"))
              .sorted()
              .collect(Collectors.joining(","));
    }
    return keys + "|" + ixscanStage.toJson();
  }

  private ExplainAnalyzeResult tryToResolveKnowStage(Document winningPlan) {
    return tryToResolveKnowStage(winningPlan, false);
  }

  private ExplainAnalyzeResult tryToResolveKnowStage(Document winningPlan, boolean mergeIndex) {
    String stage = winningPlan.getString("stage");
    if ("IXSCAN".equals(stage)) {
      return resolveExplainAnalyzeResult(
          IXSCAN,
          () ->
              resolveMatchingStages(winningPlan, (Document) winningPlan.get("filter"), mergeIndex),
          winningPlan);
    }
    if ("COLLSCAN".equals(stage)) {
      return new DefaultExplainAnalyzeResult(COLLSCAN);
    }
    boolean fetchExists = "FETCH".equals(stage);
    if (winningPlan.containsKey("inputStage")) {
      Document inputStageDoc = (Document) winningPlan.get("inputStage");
      if (fetchExists && "IXSCAN".equals(inputStageDoc.getString("stage"))) {
        return resolveExplainAnalyzeResult(
            FETCH_IXSCAN,
            () ->
                resolveMatchingStages(
                    inputStageDoc, (Document) winningPlan.get("filter"), mergeIndex),
            inputStageDoc);
      }
      ExplainAnalyzeResult innerStage = tryToResolveKnowStage(inputStageDoc, mergeIndex);
      if (innerStage != null
          && innerStage.getIndexValue() != null
          && innerStage.getIndexValue().getValue().contains("IXSCAN")) {
        return new DefaultExplainAnalyzeResult(
            fetchExists ? FETCH_IXSCAN : innerStage.getIndexValue(),
            innerStage.getIndexMatchStages(),
            innerStage.getResolutionIndexMatchStagesException(),
            innerStage.getRawIndexDocuments());
      }
      return innerStage;
    } else if (winningPlan.containsKey("inputStages")) {
      List<Document> inputStages = winningPlan.getList("inputStages", Document.class);
      boolean orStage = "OR".equals(winningPlan.get("stage"));
      List<ExplainAnalyzeResult> stages =
          inputStages.stream()
              .map(s -> tryToResolveKnowStage(s, orStage || mergeIndex))
              .filter(Objects::nonNull)
              .toList();
      if (stages.stream().anyMatch(s -> "COLLSCAN".equals(s.getIndexValue().getValue()))) {
        return new DefaultExplainAnalyzeResult(COLLSCAN);
      }
      ExplainAnalyzeResult firstIXSCANStage =
          stages.stream()
              .filter(
                  s -> s.getIndexValue() != null && s.getIndexValue().getValue().contains("IXSCAN"))
              .findFirst()
              .orElse(null);
      if (firstIXSCANStage != null) {
        List<Bson> indexMatchStages = firstIXSCANStage.getIndexMatchStages();
        Throwable exception = null;
        if (orStage) {
          List<ExplainAnalyzeResult> ixscanStages =
              stages.stream()
                  .filter(
                      s ->
                          s.getIndexValue() != null
                              && s.getIndexValue().getValue().contains("IXSCAN"))
                  .toList();
          exception =
              ixscanStages.stream()
                  .map(ExplainAnalyzeResult::getResolutionIndexMatchStagesException)
                  .filter(Objects::nonNull)
                  .findFirst()
                  .orElse(null);
          if (exception == null) {
            indexMatchStages =
                List.of(
                    new Document(
                        "$match",
                        new Document(
                            "$or",
                            ixscanStages.stream()
                                .flatMap(is -> is.getIndexMatchStages().stream())
                                .map(
                                    im -> {
                                      if (im instanceof Document) {
                                        Document dim = (Document) im;
                                        if (dim.containsKey("$match")) {
                                          return dim.get("$match");
                                        }
                                      }
                                      return im;
                                    })
                                .toList())));
          } else {
            indexMatchStages = Collections.emptyList();
          }
        }
        return new DefaultExplainAnalyzeResult(
            fetchExists ? FETCH_IXSCAN : firstIXSCANStage.getIndexValue(),
            indexMatchStages,
            exception,
            stages.stream()
                .filter(
                    s ->
                        s.getIndexValue() != null
                            && s.getIndexValue().getValue().contains("IXSCAN"))
                .filter(ei -> ei.getRawIndexDocuments() != null)
                .flatMap(ei -> ei.getRawIndexDocuments().stream())
                .collect(Collectors.toSet()));
      }
      logger.debug("Resolved stages are: {}", stages);
      return stages.stream().findFirst().orElse(new DefaultExplainAnalyzeResult(null));
    }
    return new DefaultExplainAnalyzeResult(null);
  }

  private Document extractCondition(Document filter, String key) {
    if (filter == null) return null;
    if (filter.containsKey(key)) return (Document) filter.get(key);
    if (filter.containsKey("$or")) {
      List<Document> orList = filter.getList("$or", Document.class);
      if (orList.size() == 1) return extractCondition(orList.get(0), key);
    }
    if (filter.containsKey("$and")) {
      List<Document> andList = filter.getList("$and", Document.class);
      for (Document andBranch : andList) {
        Document cond = extractCondition(andBranch, key);
        if (cond != null) return cond;
      }
    }
    return null;
  }

  private ExplainAnalyzeResult resolveExplainAnalyzeResult(
      ExplainAnalyzeResult.IndexValueRepresentation indexValueRepresentation,
      java.util.function.Supplier<List<Bson>> matchStagesSupplier,
      Bson rawIndexDocument) {
    try {
      return new DefaultExplainAnalyzeResult(
          indexValueRepresentation,
          matchStagesSupplier.get(),
          null,
          returnSetOrNull(rawIndexDocument));
    } catch (Throwable ex) {
      return new DefaultExplainAnalyzeResult(
          indexValueRepresentation, Collections.emptyList(), ex, returnSetOrNull(rawIndexDocument));
    }
  }

  private boolean startWithInfinityKey(String range) {
    return MIN_INFINITY_BOUND_PATTERN.matcher(range).find();
  }

  private boolean endsWithInfinityKey(String range) {
    return MAX_INFINITY_BOUND_PATTERN.matcher(range).find();
  }

  private List<Bson> resolveMatchingStages(
      Document indexScanStage, Document filter, boolean mergeIndex) {
    if (indexScanStage.containsKey("indexBounds")) {
      Document indexBounds = indexScanStage.get("indexBounds", Document.class);
      List<Bson> conditions = new ArrayList<>();
      Document keyPattern = indexScanStage.get("keyPattern", Document.class);
      boolean processExactAndRangeKeys = true;
      if (keyPattern != null && filter != null) {
        for (String key : keyPattern.keySet()) {
          if ("2dsphere".equals(keyPattern.get(key)) || "2d".equals(keyPattern.get(key))) {
            Document condition = extractCondition(filter, key);
            if (condition != null) {
              conditions.add(new Document(key, condition));
              processExactAndRangeKeys = false;
            }
          }
        }
      }
      if (processExactAndRangeKeys) {
        for (String key : indexBounds.keySet()) {
          if (key.startsWith("$")) {
            continue;
          }
          Object boundsObj = indexBounds.get(key);
          if (boundsObj instanceof List) {
            boolean keyIsMultiKey = isMultiKey(indexScanStage, key);
            List<?> bounds = (List<?>) boundsObj;
            List<Object> exactMatches = new ArrayList<>();
            List<ParsedRangeBound> parsedRanges = new ArrayList<>();

            String logParsedBound = "";
            for (Object boundObj : bounds) {
              try {
                if (boundObj instanceof String) {
                  String bound = (String) boundObj;
                  String parsableBound = bound;
                  boolean startInclusive = true;
                  boolean endInclusive = true;
                  if (bound.startsWith("(") || bound.startsWith("[")) {
                    if (bound.startsWith("(")) startInclusive = false;
                    parsableBound = "[" + bound.substring(1);
                  }
                  if (bound.endsWith(")") || bound.endsWith("]")) {
                    if (bound.endsWith(")")) endInclusive = false;
                    parsableBound = parsableBound.substring(0, parsableBound.length() - 1) + "]";
                  }

                  logParsedBound = parsableBound;
                  boolean minInfinity = startWithInfinityKey(parsableBound);
                  boolean maxInfinity = endsWithInfinityKey(parsableBound);
                  if (minInfinity) {
                    parsableBound =
                        MIN_INFINITY_BOUND_PATTERN.matcher(parsableBound).replaceFirst("[0");
                  }
                  if (maxInfinity) {
                    parsableBound =
                        MAX_INFINITY_BOUND_PATTERN.matcher(parsableBound).replaceFirst(" 0]");
                  }
                  org.bson.BsonArray bsonArray = org.bson.BsonArray.parse(parsableBound);
                  if (minInfinity) {
                    bsonArray.set(0, new BsonMinKey());
                  }
                  if (maxInfinity) {
                    bsonArray.set(1, new BsonMaxKey());
                  }
                  if (bsonArray.size() == 2) {
                    BsonValue min = bsonArray.get(0);
                    BsonValue max = bsonArray.get(1);

                    if (min.equals(max) && startInclusive && endInclusive) {
                      Object val = convert(min);
                      if (val != null) exactMatches.add(val);
                    } else {
                      Document rangeDoc = new Document();
                      if (!isMinInfinity(min)) {
                        Object val = convert(min);
                        if (val != null) {
                          rangeDoc.append(startInclusive ? "$gte" : "$gt", val);
                        }
                      }
                      if (!isMaxInfinity(max)) {
                        Object val = convert(max);
                        if (val != null) {
                          rangeDoc.append(endInclusive ? "$lte" : "$lt", val);
                        }
                      }
                      parsedRanges.add(
                          new ParsedRangeBound(
                              min,
                              max,
                              startInclusive,
                              endInclusive,
                              !minInfinity && min.getBsonType() == BsonType.MIN_KEY,
                              !maxInfinity && max.getBsonType() == BsonType.MAX_KEY,
                              rangeDoc));
                    }
                  }
                } else if (boundObj instanceof Number || boundObj instanceof Boolean) {
                  exactMatches.add(boundObj);
                }
              } catch (Exception e) {
                logger.debug("Failed to parse index bound: " + boundObj, e);
              }
            }
            List<Document> keyConstraints =
                buildKeyConstraints(key, keyIsMultiKey, exactMatches, parsedRanges);

            if (keyConstraints.size() == 1) {
              conditions.add(keyConstraints.get(0));
            } else if (keyConstraints.size() > 1) {
              conditions.add(new Document("$or", keyConstraints));
            }
          }
        }
      }

      if (!conditions.isEmpty()) {
        Document andOperator = new Document("$and", conditions);
        if (mergeIndex) {
          return List.of(andOperator);
        }
        return List.of(new Document("$match", andOperator));
      }
    }
    return Collections.emptyList();
  }

  private boolean isMultiKey(Document indexScanStage, String key) {
    if (!Boolean.TRUE.equals(indexScanStage.getBoolean("isMultiKey"))) {
      return false;
    }
    Document multiKeyPaths = indexScanStage.get("multiKeyPaths", Document.class);
    if (multiKeyPaths != null && multiKeyPaths.containsKey(key)) {
      Object paths = multiKeyPaths.get(key);
      if (paths instanceof List<?>) {
        return !((List<?>) paths).isEmpty();
      }
    }
    return true;
  }

  private List<Document> buildKeyConstraints(
      String key,
      boolean keyIsMultiKey,
      List<Object> exactMatches,
      List<ParsedRangeBound> parsedRanges) {
    List<Document> keyConstraints = new ArrayList<>();
    List<Object> minMaxExcluded = resolveMinMaxKeyExclusionValues(parsedRanges);
    if (!minMaxExcluded.isEmpty()) {
      Document exclusionDoc =
          minMaxExcluded.size() == 1
              ? new Document("$ne", minMaxExcluded.get(0))
              : new Document("$nin", minMaxExcluded);
      if (!exactMatches.isEmpty()) {
        Document combined = new Document("$in", exactMatches);
        combined.putAll(exclusionDoc);
        keyConstraints.add(
            keyIsMultiKey
                ? new Document(key, new Document("$elemMatch", combined))
                : new Document(key, combined));
      } else {
        keyConstraints.add(
            keyIsMultiKey
                ? new Document(key, new Document("$elemMatch", exclusionDoc))
                : new Document(key, exclusionDoc));
      }
      return keyConstraints;
    }

    if (!exactMatches.isEmpty()
        && exactMatches.stream().allMatch(e -> e instanceof BsonRegularExpression)) {
      List<Object> stringExcluded = resolveStringBracketedExclusionValues(parsedRanges);
      if (!stringExcluded.isEmpty()) {
        Document combined = new Document("$in", exactMatches);
        if (stringExcluded.size() == 1) {
          combined.append("$ne", stringExcluded.get(0));
        } else {
          combined.append("$nin", stringExcluded);
        }
        keyConstraints.add(
            keyIsMultiKey
                ? new Document(key, new Document("$elemMatch", combined))
                : new Document(key, combined));
        return keyConstraints;
      }
    }

    if (!exactMatches.isEmpty()) {
      keyConstraints.add(new Document(key, new Document("$in", exactMatches)));
    }
    for (ParsedRangeBound parsedRange : parsedRanges) {
      if (!parsedRange.rangeDoc.isEmpty()) {
        if (keyIsMultiKey && parsedRange.rangeDoc.size() > 1) {
          keyConstraints.add(new Document(key, new Document("$elemMatch", parsedRange.rangeDoc)));
        } else {
          keyConstraints.add(new Document(key, parsedRange.rangeDoc));
        }
      }
    }
    return keyConstraints;
  }

  private List<Object> resolveMinMaxKeyExclusionValues(List<ParsedRangeBound> parsedRanges) {
    if (parsedRanges.size() < 2) {
      return Collections.emptyList();
    }
    ParsedRangeBound first = parsedRanges.get(0);
    ParsedRangeBound last = parsedRanges.get(parsedRanges.size() - 1);
    if (!first.literalMinKey
        || !first.startInclusive
        || !last.literalMaxKey
        || !last.endInclusive) {
      return Collections.emptyList();
    }
    return extractAdjacentExcludedValues(parsedRanges);
  }

  private List<Object> resolveStringBracketedExclusionValues(List<ParsedRangeBound> parsedRanges) {
    if (parsedRanges.size() < 2) {
      return Collections.emptyList();
    }
    ParsedRangeBound first = parsedRanges.get(0);
    ParsedRangeBound last = parsedRanges.get(parsedRanges.size() - 1);
    if (!first.min.isString()
        || !first.min.asString().getValue().isEmpty()
        || !first.startInclusive
        || !last.max.isDocument()
        || !last.max.asDocument().isEmpty()
        || last.endInclusive) {
      return Collections.emptyList();
    }
    return extractAdjacentExcludedValues(parsedRanges);
  }

  private List<Object> extractAdjacentExcludedValues(List<ParsedRangeBound> parsedRanges) {
    List<Object> excludedValues = new ArrayList<>();
    for (int i = 0; i < parsedRanges.size() - 1; i++) {
      ParsedRangeBound current = parsedRanges.get(i);
      ParsedRangeBound next = parsedRanges.get(i + 1);
      if (current.endInclusive || next.startInclusive || !current.max.equals(next.min)) {
        return Collections.emptyList();
      }
      Object val = convert(current.max);
      if (val == null) {
        return Collections.emptyList();
      }
      excludedValues.add(val);
    }
    return excludedValues;
  }

  /**
   * Resolves index usage details for $lookup stages from the provided MongoDB explain document.
   * Supports both Slot-Based Execution Engine (EQ_LOOKUP stages inside winningPlan.queryPlan,
   * whether top-level or under $cursor) and classic engine ($lookup stages inside the stages array,
   * including execution statistics such as indexesUsed and collectionScans when present).
   *
   * @param explain the MongoDB explain document
   * @return an immutable ExplainAnalyzeLookupResult containing resolved lookup stage index details,
   *     or an empty result when explain is null or contains no lookup stages
   */
  public ExplainAnalyzeLookupResult resolveLookUpIndexes(Document explain) {
    return resolveLookUpIndexes(explain, null);
  }

  /**
   * Resolves lookup stage index usage from the provided MongoDB explain document and attempts to
   * statically enrich unresolved classic lookup stages (for example, explain outputs generated with
   * ExplainVerbosity.QUERY_PLANNER where runtime execution stats are omitted) using index
   * definitions supplied by the given IndexDefinitionSupplier. Already-resolved SBE EQ_LOOKUP
   * stages and classic lookup stages with runtime execution statistics are preserved unchanged.
   *
   * @param explain the MongoDB explain document
   * @param indexDefinitionSupplier supplier providing MongoDB index definitions for a database,
   *     collection, and foreign field; may be null
   * @return an immutable ExplainAnalyzeLookupResult containing resolved and statically enriched
   *     lookup stage index details, or an empty result when explain is null or contains no lookup
   *     stages
   */
  public ExplainAnalyzeLookupResult tryEnrichLookUpIndexesByIndexDefinitions(
      Document explain, IndexDefinitionSupplier indexDefinitionSupplier) {
    return resolveLookUpIndexes(explain, indexDefinitionSupplier);
  }

  /**
   * Resolves $graphLookup stage index usage from the provided MongoDB explain document. Inspects
   * both top-level $graphLookup stages inside the stages array and nested $graphLookup stages
   * inside $lookup sub-pipelines in execution order, reading indexesUsed and collectionScans when
   * present.
   *
   * @param explain the MongoDB explain document
   * @return an immutable ExplainAnalyzeGraphLookupResult containing resolved $graphLookup stage
   *     details, or an empty result when explain is null or contains no $graphLookup stages
   */
  public ExplainAnalyzeGraphLookupResult resolveGraphLookUpIndexes(Document explain) {
    return resolveGraphLookUpIndexes(explain, null);
  }

  /**
   * Resolves $graphLookup stage index usage from the provided MongoDB explain document and attempts
   * to statically enrich unresolved $graphLookup stages (including stages on MongoDB versions such
   * as 6.0 where $graphLookup does not emit indexesUsed or collectionScans) using index definitions
   * supplied by the given IndexDefinitionSupplier against connectToField. Stages that already have
   * runtime index statistics are preserved unchanged.
   *
   * @param explain the MongoDB explain document
   * @param indexDefinitionSupplier supplier providing MongoDB index definitions for a database,
   *     collection, and connectToField; may be null
   * @return an immutable ExplainAnalyzeGraphLookupResult containing resolved and statically
   *     enriched $graphLookup stage index details, or an empty result when explain is null or
   *     contains no $graphLookup stages
   */
  public ExplainAnalyzeGraphLookupResult tryEnrichGraphLookUpIndexesByIndexDefinitions(
      Document explain, IndexDefinitionSupplier indexDefinitionSupplier) {
    return resolveGraphLookUpIndexes(explain, indexDefinitionSupplier);
  }

  private ExplainAnalyzeGraphLookupResult resolveGraphLookUpIndexes(
      Document explain, IndexDefinitionSupplier indexDefinitionSupplier) {
    DefaultExplainAnalyzeGraphLookupResult.Builder resultBuilder =
        DefaultExplainAnalyzeGraphLookupResult.builder();
    if (explain == null) {
      return resultBuilder.build();
    }

    Object stagesObj = explain.get("stages");
    if (stagesObj instanceof List<?>) {
      Document queryPlanner = extractQueryPlanner(explain);
      String dbName = resolveDatabaseName(explain, queryPlanner);
      collectGraphLookupStages((List<?>) stagesObj, dbName, indexDefinitionSupplier, resultBuilder);
    }

    return resultBuilder.build();
  }

  private void collectGraphLookupStages(
      List<?> stages,
      String dbName,
      IndexDefinitionSupplier indexDefinitionSupplier,
      DefaultExplainAnalyzeGraphLookupResult.Builder resultBuilder) {
    for (Object stageObj : stages) {
      if (!(stageObj instanceof Document)) {
        continue;
      }
      Document stageDoc = (Document) stageObj;

      Object graphLookupObj = stageDoc.get("$graphLookup");
      if (graphLookupObj instanceof Document) {
        Document graphLookupDoc = (Document) graphLookupObj;
        String from = graphLookupDoc.getString("from");
        String connectToField = graphLookupDoc.getString("connectToField");

        List<String> indexesUsed = extractIndexesUsed(stageDoc);
        Number collectionScans =
            stageDoc.get("collectionScans") instanceof Number
                ? (Number) stageDoc.get("collectionScans")
                : null;
        ExplainAnalyzeResult.HasIndexValue indexValue =
            resolveClassicLookupIndexValue(indexesUsed, collectionScans);
        String indexName = !indexesUsed.isEmpty() ? String.join(", ", indexesUsed) : null;

        if (indexValue == null && indexDefinitionSupplier != null) {
          String enrichedIndexName =
              resolveEnrichedGraphLookupIndexName(
                  from, connectToField, dbName, indexDefinitionSupplier);
          if (enrichedIndexName != null) {
            indexValue = FETCH_IXSCAN;
            indexName = enrichedIndexName;
          }
        }

        Integer maxDepth =
            graphLookupDoc.get("maxDepth") instanceof Number
                ? ((Number) graphLookupDoc.get("maxDepth")).intValue()
                : null;

        resultBuilder.addGraphLookUpStageIndexAnalyzeResult(
            DefaultExplainAnalyzeGraphLookupResult.DefaultGraphLookUpStageIndexAnalyzeResult
                .builder()
                .withIndexValue(indexValue)
                .withForeignCollection(qualifyCollectionName(dbName, from))
                .withStartWith(extractStartWith(graphLookupDoc.get("startWith")))
                .withConnectFromField(graphLookupDoc.getString("connectFromField"))
                .withConnectToField(connectToField)
                .withAsField(graphLookupDoc.getString("as"))
                .withMaxDepth(maxDepth)
                .withDepthField(graphLookupDoc.getString("depthField"))
                .withIndexName(indexName)
                .build());
      }

      Object lookupObj = stageDoc.get("$lookup");
      if (lookupObj instanceof Document) {
        Object pipelineObj = ((Document) lookupObj).get("pipeline");
        if (pipelineObj instanceof List<?>) {
          collectGraphLookupStages(
              (List<?>) pipelineObj, dbName, indexDefinitionSupplier, resultBuilder);
        }
      }
    }
  }

  private String resolveEnrichedGraphLookupIndexName(
      String from,
      String connectToField,
      String defaultDbName,
      IndexDefinitionSupplier indexDefinitionSupplier) {
    if (from == null || from.isBlank() || connectToField == null || connectToField.isBlank()) {
      return null;
    }

    String qualifiedCollection = qualifyCollectionName(defaultDbName, from);
    String targetDb = null;
    String targetCollection = qualifiedCollection;
    int dotIndex = qualifiedCollection.indexOf('.');
    if (dotIndex > 0 && dotIndex < qualifiedCollection.length() - 1) {
      targetDb = qualifiedCollection.substring(0, dotIndex);
      targetCollection = qualifiedCollection.substring(dotIndex + 1);
    }

    Document indexDef =
        indexDefinitionSupplier.findIndexDefinition(targetDb, targetCollection, connectToField);
    if (!isMatchingEqualityIndexDefinition(indexDef, connectToField)) {
      return null;
    }
    String resolvedIndexName = indexDef.getString("name");
    return (resolvedIndexName != null && !resolvedIndexName.isBlank()) ? resolvedIndexName : null;
  }

  private String extractStartWith(Object startWithObj) {
    if (startWithObj == null) {
      return null;
    }
    if (startWithObj instanceof String) {
      return (String) startWithObj;
    }
    if (startWithObj instanceof Document) {
      return ((Document) startWithObj).toJson();
    }
    return startWithObj.toString();
  }

  private ExplainAnalyzeLookupResult resolveLookUpIndexes(
      Document explain, IndexDefinitionSupplier indexDefinitionSupplier) {
    DefaultExplainAnalyzeLookupResult.Builder resultBuilder =
        DefaultExplainAnalyzeLookupResult.builder();
    if (explain == null) {
      return resultBuilder.build();
    }

    Document queryPlanner = extractQueryPlanner(explain);
    if (queryPlanner != null) {
      Object winningPlanObj = queryPlanner.get("winningPlan");
      if (winningPlanObj instanceof Document) {
        Document winningPlan = (Document) winningPlanObj;
        Object queryPlanObj = winningPlan.get("queryPlan");
        Document rootPlan =
            queryPlanObj instanceof Document ? (Document) queryPlanObj : winningPlan;
        collectEqLookupStages(rootPlan, resultBuilder);
      }
    }

    collectClassicLookupStages(explain, queryPlanner, indexDefinitionSupplier, resultBuilder);

    return resultBuilder.build();
  }

  private Document extractQueryPlanner(Document explain) {
    Object queryPlannerObj = explain.get("queryPlanner");
    if (queryPlannerObj instanceof Document) {
      return (Document) queryPlannerObj;
    }
    Object stagesObj = explain.get("stages");
    if (stagesObj instanceof List<?>) {
      for (Object stageObj : (List<?>) stagesObj) {
        if (stageObj instanceof Document) {
          Object cursorObj = ((Document) stageObj).get("$cursor");
          if (cursorObj instanceof Document) {
            Object cursorQueryPlannerObj = ((Document) cursorObj).get("queryPlanner");
            if (cursorQueryPlannerObj instanceof Document) {
              return (Document) cursorQueryPlannerObj;
            }
          }
        }
      }
    }
    return null;
  }

  private void collectEqLookupStages(
      Document planNode, DefaultExplainAnalyzeLookupResult.Builder resultBuilder) {
    if (planNode == null) {
      return;
    }

    Object inputStageObj = planNode.get("inputStage");
    if (inputStageObj instanceof Document) {
      collectEqLookupStages((Document) inputStageObj, resultBuilder);
    }

    Object inputStagesObj = planNode.get("inputStages");
    if (inputStagesObj instanceof List<?>) {
      for (Object childStageObj : (List<?>) inputStagesObj) {
        if (childStageObj instanceof Document) {
          collectEqLookupStages((Document) childStageObj, resultBuilder);
        }
      }
    }

    Object outerStageObj = planNode.get("outerStage");
    if (outerStageObj instanceof Document) {
      collectEqLookupStages((Document) outerStageObj, resultBuilder);
    }

    Object innerStageObj = planNode.get("innerStage");
    if (innerStageObj instanceof Document) {
      collectEqLookupStages((Document) innerStageObj, resultBuilder);
    }

    if ("EQ_LOOKUP".equals(planNode.getString("stage"))) {
      String strategy = planNode.getString("strategy");
      String indexName = planNode.getString("indexName");
      resultBuilder.addLookUpStageIndexAnalyzeResult(
          DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
              .withIndexValue(resolveEqLookupIndexValue(strategy, indexName))
              .withForeignCollection(planNode.getString("foreignCollection"))
              .withLocalField(planNode.getString("localField"))
              .withForeignField(planNode.getString("foreignField"))
              .withAsField(planNode.getString("asField"))
              .withStrategy(strategy)
              .withIndexName(indexName)
              .build());
    }
  }

  private ExplainAnalyzeResult.HasIndexValue resolveEqLookupIndexValue(
      String strategy, String indexName) {
    if ((indexName != null && !indexName.isBlank())
        || "IndexedLoopJoin".equals(strategy)
        || "DynamicIndexedLoopJoin".equals(strategy)) {
      return FETCH_IXSCAN;
    }
    if (strategy != null && !strategy.isBlank()) {
      return COLLSCAN;
    }
    return null;
  }

  private void collectClassicLookupStages(
      Document explain,
      Document queryPlanner,
      IndexDefinitionSupplier indexDefinitionSupplier,
      DefaultExplainAnalyzeLookupResult.Builder resultBuilder) {
    Object stagesObj = explain.get("stages");
    if (!(stagesObj instanceof List<?>)) {
      return;
    }

    String dbName = resolveDatabaseName(explain, queryPlanner);
    for (Object stageObj : (List<?>) stagesObj) {
      if (!(stageObj instanceof Document)) {
        continue;
      }
      Document stageDoc = (Document) stageObj;
      Object lookupObj = stageDoc.get("$lookup");
      if (!(lookupObj instanceof Document)) {
        continue;
      }
      Document lookupDoc = (Document) lookupObj;
      List<String> indexesUsed = extractIndexesUsed(stageDoc);
      Number collectionScans =
          stageDoc.get("collectionScans") instanceof Number
              ? (Number) stageDoc.get("collectionScans")
              : null;
      ExplainAnalyzeResult.HasIndexValue indexValue =
          resolveClassicLookupIndexValue(indexesUsed, collectionScans);
      String indexName = !indexesUsed.isEmpty() ? String.join(", ", indexesUsed) : null;

      if (indexValue == null && indexDefinitionSupplier != null) {
        List<String> enrichedIndexNames =
            resolveEnrichedClassicLookupIndexNames(lookupDoc, dbName, indexDefinitionSupplier);
        if (enrichedIndexNames != null && !enrichedIndexNames.isEmpty()) {
          indexValue = FETCH_IXSCAN;
          indexName = String.join(", ", enrichedIndexNames);
        }
      }

      resultBuilder.addLookUpStageIndexAnalyzeResult(
          DefaultExplainAnalyzeLookupResult.DefaultLookUpStageIndexAnalyzeResult.builder()
              .withIndexValue(indexValue)
              .withForeignCollection(qualifyCollectionName(dbName, lookupDoc.getString("from")))
              .withLocalField(lookupDoc.getString("localField"))
              .withForeignField(lookupDoc.getString("foreignField"))
              .withAsField(lookupDoc.getString("as"))
              .withStrategy(null)
              .withIndexName(indexName)
              .build());
    }
  }

  private List<String> resolveEnrichedClassicLookupIndexNames(
      Document outerLookupDoc,
      String defaultDbName,
      IndexDefinitionSupplier indexDefinitionSupplier) {
    List<Document> lookupDocs = new ArrayList<>();
    collectNestedLookupDocuments(outerLookupDoc, lookupDocs);

    Set<String> resolvedIndexNames = new LinkedHashSet<>();
    for (Document currentLookup : lookupDocs) {
      String from = currentLookup.getString("from");
      String foreignField = currentLookup.getString("foreignField");
      if (from == null || from.isBlank() || foreignField == null || foreignField.isBlank()) {
        return null;
      }

      String qualifiedCollection = qualifyCollectionName(defaultDbName, from);
      String targetDb = null;
      String targetCollection = qualifiedCollection;
      int dotIndex = qualifiedCollection.indexOf('.');
      if (dotIndex > 0 && dotIndex < qualifiedCollection.length() - 1) {
        targetDb = qualifiedCollection.substring(0, dotIndex);
        targetCollection = qualifiedCollection.substring(dotIndex + 1);
      }

      Document indexDef =
          indexDefinitionSupplier.findIndexDefinition(targetDb, targetCollection, foreignField);
      if (!isMatchingEqualityIndexDefinition(indexDef, foreignField)) {
        return null;
      }
      String resolvedIndexName = indexDef.getString("name");
      if (resolvedIndexName == null || resolvedIndexName.isBlank()) {
        return null;
      }
      resolvedIndexNames.add(resolvedIndexName);
    }

    return new ArrayList<>(resolvedIndexNames);
  }

  private void collectNestedLookupDocuments(Document lookupDoc, List<Document> target) {
    if (lookupDoc == null) {
      return;
    }
    target.add(lookupDoc);
    Object pipelineObj = lookupDoc.get("pipeline");
    if (pipelineObj instanceof List<?>) {
      for (Object stageObj : (List<?>) pipelineObj) {
        if (stageObj instanceof Document) {
          Object nestedLookupObj = ((Document) stageObj).get("$lookup");
          if (nestedLookupObj instanceof Document) {
            collectNestedLookupDocuments((Document) nestedLookupObj, target);
          }
        }
      }
    }
  }

  private boolean isMatchingEqualityIndexDefinition(Document indexDef, String foreignField) {
    if (indexDef == null || foreignField == null || foreignField.isBlank()) {
      return false;
    }
    if (indexDef.get("partialFilterExpression") != null) {
      return false;
    }
    Object keyObj = indexDef.get("key");
    if (!(keyObj instanceof Document)) {
      return false;
    }
    Document keyDoc = (Document) keyObj;
    if (keyDoc.isEmpty()) {
      return false;
    }
    Map.Entry<String, Object> firstEntry = keyDoc.entrySet().iterator().next();
    if (!foreignField.equals(firstEntry.getKey())) {
      return false;
    }
    Object keyType = firstEntry.getValue();
    if (keyType instanceof Number) {
      double numericVal = ((Number) keyType).doubleValue();
      return numericVal == 1.0 || numericVal == -1.0;
    }
    if (keyType instanceof BsonNumber) {
      double numericVal = ((BsonNumber) keyType).doubleValue();
      return numericVal == 1.0 || numericVal == -1.0;
    }
    if (keyType instanceof String) {
      return "hashed".equals(keyType);
    }
    if (keyType instanceof BsonString) {
      return "hashed".equals(((BsonString) keyType).getValue());
    }
    return false;
  }

  private String resolveDatabaseName(Document explain, Document queryPlanner) {
    Object commandObj = explain.get("command");
    if (commandObj instanceof Document) {
      String db = ((Document) commandObj).getString("$db");
      if (db != null && !db.isBlank()) {
        return db;
      }
    }
    if (queryPlanner != null) {
      String namespace = queryPlanner.getString("namespace");
      if (namespace != null) {
        int dotIndex = namespace.indexOf('.');
        if (dotIndex > 0) {
          return namespace.substring(0, dotIndex);
        }
      }
    }
    return null;
  }

  private String qualifyCollectionName(String dbName, String collectionName) {
    if (collectionName == null) {
      return null;
    }
    if (!collectionName.contains(".") && dbName != null && !dbName.isBlank()) {
      return dbName + "." + collectionName;
    }
    return collectionName;
  }

  private List<String> extractIndexesUsed(Document stageDoc) {
    Object indexesUsedObj = stageDoc.get("indexesUsed");
    if (!(indexesUsedObj instanceof List<?>)) {
      return Collections.emptyList();
    }
    List<String> result = new ArrayList<>();
    for (Object item : (List<?>) indexesUsedObj) {
      if (item instanceof String && !((String) item).isBlank()) {
        result.add((String) item);
      }
    }
    return result;
  }

  private ExplainAnalyzeResult.HasIndexValue resolveClassicLookupIndexValue(
      List<String> indexesUsed, Number collectionScans) {
    if (collectionScans != null && collectionScans.longValue() > 0) {
      return COLLSCAN;
    }
    if (indexesUsed != null && !indexesUsed.isEmpty()) {
      return FETCH_IXSCAN;
    }
    return null;
  }

  /**
   * Functional interface supplying a MongoDB index definition document (as returned by listIndexes)
   * matching a target database, collection, and foreign field.
   */
  @FunctionalInterface
  public interface IndexDefinitionSupplier {

    /**
     * Finds a MongoDB index definition document for the specified namespace and foreign field.
     *
     * @param database the database name, or null if unavailable in the explain document
     * @param collection the foreign collection name
     * @param foreignField the lookup foreign field name
     * @return the matching MongoDB index definition document, or null if no matching index exists
     */
    Document findIndexDefinition(String database, String collection, String foreignField);
  }

  private static final class ParsedRangeBound {
    private final BsonValue min;
    private final BsonValue max;
    private final boolean startInclusive;
    private final boolean endInclusive;
    private final boolean literalMinKey;
    private final boolean literalMaxKey;
    private final Document rangeDoc;

    private ParsedRangeBound(
        BsonValue min,
        BsonValue max,
        boolean startInclusive,
        boolean endInclusive,
        boolean literalMinKey,
        boolean literalMaxKey,
        Document rangeDoc) {
      this.min = min;
      this.max = max;
      this.startInclusive = startInclusive;
      this.endInclusive = endInclusive;
      this.literalMinKey = literalMinKey;
      this.literalMaxKey = literalMaxKey;
      this.rangeDoc = rangeDoc;
    }
  }

  private Object convert(BsonValue value) {
    if (value.isString()) return value.asString().getValue();
    if (value.isInt32()) return value.asInt32().getValue();
    if (value.isInt64()) return value.asInt64().getValue();
    if (value.isDouble()) return value.asDouble().getValue();
    if (value.isBoolean()) return value.asBoolean().getValue();
    if (value.isRegularExpression()) return value.asRegularExpression();
    if (value.isBinary()) return value.asBinary();
    if (value.isDateTime()) return value.asDateTime();
    return null;
  }

  private boolean isMinInfinity(BsonValue value) {
    if (value.getBsonType() == BsonType.MIN_KEY) return true;
    if (value.isDouble() && value.asDouble().getValue() == Double.NEGATIVE_INFINITY) return true;
    if (value.isString()) {
      String s = value.asString().getValue();
      return "-inf".equals(s) || "-inf.0".equals(s) || "-Infinity".equals(s);
    }
    return false;
  }

  private boolean isMaxInfinity(BsonValue value) {
    if (value.getBsonType() == BsonType.MAX_KEY) return true;
    if (value.isDouble() && value.asDouble().getValue() == Double.POSITIVE_INFINITY) return true;
    if (value.isString()) {
      String s = value.asString().getValue();
      return "inf".equals(s)
          || "+inf".equals(s)
          || "inf.0".equals(s)
          || "+inf.0".equals(s)
          || "Infinity".equals(s)
          || "+Infinity".equals(s);
    }
    return false;
  }

  private static final class DefaultExplainAnalyzeResult implements ExplainAnalyzeResult {

    private final HasIndexValue hasIndexValue;
    private final List<Bson> indexMatchStages;
    private final Throwable exception;
    private final Set<Bson> rawIndexDocument;

    public DefaultExplainAnalyzeResult(HasIndexValue hasIndexValue) {
      this(hasIndexValue, Collections.emptyList(), null);
    }

    public DefaultExplainAnalyzeResult(HasIndexValue hasIndexValue, List<Bson> indexMatchStages) {
      this(hasIndexValue, indexMatchStages, null);
    }

    public DefaultExplainAnalyzeResult(
        HasIndexValue hasIndexValue, List<Bson> indexMatchStages, Throwable exception) {
      this(hasIndexValue, indexMatchStages, exception, null);
    }

    public DefaultExplainAnalyzeResult(
        HasIndexValue hasIndexValue,
        List<Bson> indexMatchStages,
        Throwable exception,
        Set<Bson> rawIndexDocument) {
      this.hasIndexValue = hasIndexValue;
      this.indexMatchStages = indexMatchStages;
      this.exception = exception;
      this.rawIndexDocument = rawIndexDocument;
    }

    @Override
    public HasIndexValue getIndexValue() {
      return hasIndexValue;
    }

    @Override
    public List<Bson> getIndexMatchStages() {
      return indexMatchStages;
    }

    @Override
    public Throwable getResolutionIndexMatchStagesException() {
      return exception;
    }

    public Set<Bson> getRawIndexDocuments() {
      return rawIndexDocument;
    }
  }
}
