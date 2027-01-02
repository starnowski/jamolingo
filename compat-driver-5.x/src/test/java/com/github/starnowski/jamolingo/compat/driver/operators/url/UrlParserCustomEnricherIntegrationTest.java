package com.github.starnowski.jamolingo.compat.driver.operators.url;

import static com.github.starnowski.jamolingo.AbstractItTest.TEST_DATABASE;
import static com.github.starnowski.jamolingo.compat.driver.operators.expand.nestedtree.ExpandOperatorWithHandlingTreeRelationsTestProperties.CATEGORY_COLLECTION;
import static com.github.starnowski.jamolingo.compat.driver.operators.expand.nestedtree.ExpandOperatorWithHandlingTreeRelationsTestProperties.TREETYPE1_COLLECTION;
import static com.github.starnowski.jamolingo.compat.driver.operators.expand.nestedtree.ExpandOperatorWithHandlingTreeRelationsTestProperties.TREETYPE2_COLLECTION;

import com.github.starnowski.jamolingo.AbstractItTest;
import com.github.starnowski.jamolingo.core.api.EdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.operators.CustomAggregationPipelineEnricher;
import com.github.starnowski.jamolingo.core.operators.DefaultCustomOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;
import com.github.starnowski.jamolingo.core.operators.url.DefaultUrlParserContext;
import com.github.starnowski.jamolingo.core.operators.url.UrlParser;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserContext;
import com.github.starnowski.jamolingo.core.operators.url.UrlParserMode;
import com.github.starnowski.jamolingo.core.operators.url.UrlResult;
import com.github.starnowski.jamolingo.junit5.MongoDocument;
import com.github.starnowski.jamolingo.junit5.MongoSetup;
import com.github.starnowski.jamolingo.test.utils.quarkus.EmbeddedMongoResource;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import io.quarkus.test.common.QuarkusTestResource;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.olingo.commons.api.edm.Edm;
import org.apache.olingo.server.api.OData;
import org.apache.olingo.server.api.uri.UriInfo;
import org.apache.olingo.server.core.uri.parser.Parser;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

@MongoSetup(
    batchInsertToCollection = true,
    mongoDocuments = {
      @MongoDocument(
          database = TEST_DATABASE,
          collection = CATEGORY_COLLECTION,
          bsonFilePath = "bson/expand/tree/category1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = CATEGORY_COLLECTION,
          bsonFilePath = "bson/expand/tree/category2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_3.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE1_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_4.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_1.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_2.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_1_t2_3.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2_t2_4.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2_t2_5.json"),
      @MongoDocument(
          database = TEST_DATABASE,
          collection = TREETYPE2_COLLECTION,
          bsonFilePath = "bson/expand/tree/t1_2_t2_6.json")
    })
@QuarkusTest
@QuarkusTestResource(value = EmbeddedMongoResource.class, restrictToAnnotatedClass = true)
public class UrlParserCustomEnricherIntegrationTest extends AbstractItTest {

  @Inject MongoClient mongoClient;

  private static CustomAggregationPipelineEnricher singleStageEnricher(Document stage) {
    return (uriInfo, context) ->
        DefaultCustomOperatorResult.builder().withStageObjects(List.of(stage)).build();
  }

  private static CustomAggregationPipelineEnricher orderByTieBreakerEnricher(
      int tieBreakerDirection) {
    return (uriInfo, ctx) -> {
      if (ctx.getCurrentOperatorResult().isPresent()) {
        OlingoOperatorResult current = ctx.getCurrentOperatorResult().get();
        Document sortStage = (Document) current.getStageObjects().get(0);
        Document mergedSort = new Document(sortStage.get("$sort", Document.class));
        if (!mergedSort.containsKey("_id")) {
          mergedSort.append("_id", tieBreakerDirection);
        }
        List<String> usedProps = new ArrayList<>(current.getUsedMongoDocumentProperties());
        if (!usedProps.contains("_id")) {
          usedProps.add("_id");
        }
        return DefaultCustomOperatorResult.builder()
            .withOperatorType(ctx.getOperatorType())
            .withStageObjects(List.of(new Document("$sort", mergedSort)))
            .withUsedMongoDocumentProperties(usedProps)
            .withReplaceTargetOperatorResult(true)
            .build();
      }
      return DefaultCustomOperatorResult.builder()
          .withOperatorType(ctx.getOperatorType())
          .withStageObjects(
              List.of(new Document("$sort", new Document("_id", tieBreakerDirection))))
          .withUsedMongoDocumentProperties(List.of("_id"))
          .withReplaceTargetOperatorResult(true)
          .build();
    };
  }

  private MongoCollection<Document> treeType1Collection() {
    MongoDatabase database = mongoClient.getDatabase(TEST_DATABASE);
    return database.getCollection(TREETYPE1_COLLECTION);
  }

  private UriInfo parseTreeType1Uri(String query) throws Exception {
    Edm edm = loadEmdProvider("edm/tree_types.xml");
    return new Parser(edm, OData.newInstance()).parseUri("treeType1s", query, null, null);
  }

  @Test
  public void shouldExecuteRootMatchEnricherBeforeFilterAcrossListCountAndListCountModes()
      throws Exception {
    // GIVEN: 4 TreeType1 documents (categoryId=1: _id 1,2; categoryId=2: _id 3,4)
    UriInfo uriInfo = parseTreeType1Uri("$filter=index ge 1&$orderby=index desc&$top=1");
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST, UrlParserMode.COUNT, UrlParserMode.LIST_COUNT)
            .addRootCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.FILTER,
                singleStageEnricher(new Document("$match", new Document("categoryId", 1))))
            .addRootCustomAggregationPipelineEnricherAfter(
                OlingoOperatorType.URL_LIST_COUNT,
                singleStageEnricher(
                    new Document(
                        "$addFields",
                        new Document(
                            "totalMatched",
                            new Document(
                                "$ifNull",
                                List.of(
                                    new Document("$arrayElemAt", List.of("$count.count", 0)),
                                    0))))))
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> urlResults = tested.parse(uriInfo, context);
    Assertions.assertEquals(3, urlResults.size());

    List<Document> listDocs =
        treeType1Collection()
            .aggregate(urlResults.get(0).getStageObjects())
            .into(new ArrayList<>());
    List<Document> countDocs =
        treeType1Collection()
            .aggregate(urlResults.get(1).getStageObjects())
            .into(new ArrayList<>());
    List<Document> listCountDocs =
        treeType1Collection()
            .aggregate(urlResults.get(2).getStageObjects())
            .into(new ArrayList<>());

    // THEN: LIST returns only _id=2 (highest index within categoryId=1, limited to top 1)
    Assertions.assertEquals(1, listDocs.size());
    Assertions.assertEquals(2, listDocs.get(0).getInteger("_id"));

    // THEN: COUNT returns 2 (both categoryId=1 docs matching root enricher + $filter)
    Assertions.assertEquals(1, countDocs.size());
    Assertions.assertEquals(2, countDocs.get(0).getInteger("count"));

    // THEN: LIST_COUNT returns $facet count=2, list=[_id=2], plus AFTER URL_LIST_COUNT
    // totalMatched=2
    Assertions.assertEquals(1, listCountDocs.size());
    Document facetResult = listCountDocs.get(0);
    Assertions.assertEquals(2, facetResult.getInteger("totalMatched"));
    List<Document> facetCount = facetResult.getList(UrlResult.FACET_COUNT_KEY, Document.class);
    List<Document> facetList = facetResult.getList(UrlResult.FACET_LIST_KEY, Document.class);
    Assertions.assertEquals(1, facetCount.size());
    Assertions.assertEquals(2, facetCount.get(0).getInteger("count"));
    Assertions.assertEquals(1, facetList.size());
    Assertions.assertEquals(2, facetList.get(0).getInteger("_id"));
  }

  @Test
  public void shouldInjectAddFieldsBeforeOrderByAndAfterSelectInMongoDb() throws Exception {
    // GIVEN
    UriInfo uriInfo =
        parseTreeType1Uri("$filter=categoryId eq 1&$orderby=index asc&$select=_id,index");
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .addRootCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.ORDERBY,
                singleStageEnricher(
                    new Document(
                        "$addFields",
                        new Document(
                            "invertedIndex", new Document("$multiply", List.of("$index", -1))))))
            .addRootCustomAggregationPipelineEnricherAfter(
                OlingoOperatorType.ORDERBY,
                singleStageEnricher(new Document("$sort", new Document("invertedIndex", 1))))
            .addRootCustomAggregationPipelineEnricherAfter(
                OlingoOperatorType.SELECT,
                singleStageEnricher(new Document("$addFields", new Document("enriched", true))))
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    UrlResult result = tested.parse(uriInfo, context).get(0);
    List<Document> docs =
        treeType1Collection().aggregate(result.getStageObjects()).into(new ArrayList<>());

    // THEN: sorted by invertedIndex asc (_id=2 then _id=1), projected to _id & index, then
    // enriched=true added
    Assertions.assertEquals(2, docs.size());
    Assertions.assertEquals(2, docs.get(0).getInteger("_id"));
    Assertions.assertEquals(2, docs.get(0).getInteger("index"));
    Assertions.assertEquals(Boolean.TRUE, docs.get(0).getBoolean("enriched"));
    Assertions.assertFalse(docs.get(0).containsKey("categoryId"));
    Assertions.assertFalse(docs.get(0).containsKey("invertedIndex"));

    Assertions.assertEquals(1, docs.get(1).getInteger("_id"));
    Assertions.assertEquals(1, docs.get(1).getInteger("index"));
    Assertions.assertEquals(Boolean.TRUE, docs.get(1).getBoolean("enriched"));
    Assertions.assertFalse(docs.get(1).containsKey("categoryId"));
    Assertions.assertFalse(docs.get(1).containsKey("invertedIndex"));
  }

  @Test
  public void shouldFilterPlainExpandChildrenUsingGlobalAndExpandEnrichersInMongoDb()
      throws Exception {
    // GIVEN: plain $expand=treeType2s without inner $filter
    // For treeType1 _id=1, treeType2s has _id=1 (cat 1), _id=2 (cat 1), _id=3 (cat 2)
    UriInfo uriInfo = parseTreeType1Uri("$filter=_id eq 1&$expand=treeType2s");
    UrlParser tested = new UrlParser();

    UrlParserContext globalContext =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .addGlobalCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.FILTER,
                singleStageEnricher(new Document("$match", new Document("categoryId", 1))))
            .build();

    UrlParserContext expandOnlyContext =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .addExpandCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.FILTER,
                singleStageEnricher(new Document("$match", new Document("categoryId", 2))))
            .build();

    // WHEN
    List<Document> globalDocs =
        treeType1Collection()
            .aggregate(tested.parse(uriInfo, globalContext).get(0).getStageObjects())
            .into(new ArrayList<>());
    List<Document> expandOnlyDocs =
        treeType1Collection()
            .aggregate(tested.parse(uriInfo, expandOnlyContext).get(0).getStageObjects())
            .into(new ArrayList<>());

    // THEN: Global enricher filters both root (t1_1 has categoryId=1) and expanded children (only
    // cat 1: _id 1, 2)
    Assertions.assertEquals(1, globalDocs.size());
    List<Integer> globalChildIds =
        globalDocs.get(0).getList("treeType2s", Document.class).stream()
            .map(doc -> doc.getInteger("_id"))
            .sorted()
            .toList();
    Assertions.assertEquals(List.of(1, 2), globalChildIds);

    // THEN: Expand-only enricher does NOT filter root (t1_1 has categoryId=1), and filters children
    // to cat 2 (_id 3)
    Assertions.assertEquals(1, expandOnlyDocs.size());
    List<Integer> expandOnlyChildIds =
        expandOnlyDocs.get(0).getList("treeType2s", Document.class).stream()
            .map(doc -> doc.getInteger("_id"))
            .toList();
    Assertions.assertEquals(List.of(3), expandOnlyChildIds);
  }

  @Test
  public void shouldApplyRootAndExpandOverridesOverGlobalEnricherInMongoDb() throws Exception {
    // GIVEN
    UriInfo uriInfo = parseTreeType1Uri("$orderby=_id asc&$expand=treeType2s");
    UrlParser tested = new UrlParser();

    // 1. Both Root and Expand override Global for (FILTER, BEFORE)
    UrlParserContext bothOverrideContext =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .addGlobalCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.FILTER,
                singleStageEnricher(new Document("$match", new Document("categoryId", 1))))
            .addRootCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.FILTER,
                singleStageEnricher(new Document("$match", new Document("_id", 1))))
            .addExpandCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.FILTER,
                singleStageEnricher(new Document("$match", new Document("categoryId", 2))))
            .build();

    // 2. Root overrides Global for (FILTER, BEFORE), while Expand falls back to Global
    // (categoryId=1)
    UrlParserContext rootOnlyOverrideContext =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .addGlobalCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.FILTER,
                singleStageEnricher(new Document("$match", new Document("categoryId", 1))))
            .addRootCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.FILTER,
                singleStageEnricher(new Document("$match", new Document("_id", 2))))
            .build();

    // WHEN
    List<Document> bothOverrideDocs =
        treeType1Collection()
            .aggregate(tested.parse(uriInfo, bothOverrideContext).get(0).getStageObjects())
            .into(new ArrayList<>());
    List<Document> rootOnlyOverrideDocs =
        treeType1Collection()
            .aggregate(tested.parse(uriInfo, rootOnlyOverrideContext).get(0).getStageObjects())
            .into(new ArrayList<>());

    // THEN 1: Root returns only _id=1; Expand returns only categoryId=2 child (_id=3)
    Assertions.assertEquals(1, bothOverrideDocs.size());
    Assertions.assertEquals(1, bothOverrideDocs.get(0).getInteger("_id"));
    List<Integer> bothOverrideChildIds =
        bothOverrideDocs.get(0).getList("treeType2s", Document.class).stream()
            .map(doc -> doc.getInteger("_id"))
            .toList();
    Assertions.assertEquals(List.of(3), bothOverrideChildIds);

    // THEN 2: Root returns only _id=2; Expand falls back to Global (categoryId=1 -> children _id 4,
    // 5; excludes _id 6)
    Assertions.assertEquals(1, rootOnlyOverrideDocs.size());
    Assertions.assertEquals(2, rootOnlyOverrideDocs.get(0).getInteger("_id"));
    List<Integer> rootOnlyOverrideChildIds =
        rootOnlyOverrideDocs.get(0).getList("treeType2s", Document.class).stream()
            .map(doc -> doc.getInteger("_id"))
            .sorted()
            .toList();
    Assertions.assertEquals(List.of(4, 5), rootOnlyOverrideChildIds);
  }

  @Test
  public void shouldAmendOrderByWithTieBreakerAndEmitDefaultSortInListModeWithPagination()
      throws Exception {
    // GIVEN: 4 TreeType1 docs with tied categoryId values:
    // categoryId=1 -> _id=1, _id=2; categoryId=2 -> _id=3, _id=4
    // Sorting by categoryId asc + tie-breaker _id desc yields deterministic order: [2, 1, 4, 3]
    // (neither {categoryId: 1} alone nor {_id: -1} alone produces [2, 1, 4, 3])
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .addRootCustomAggregationPipelineEnricherAfter(
                OlingoOperatorType.ORDERBY, orderByTieBreakerEnricher(-1))
            .build();
    UrlParser tested = new UrlParser();

    // WHEN 1: Full list with $orderby=categoryId asc
    UrlResult fullResult =
        tested.parse(parseTreeType1Uri("$orderby=categoryId asc"), context).get(0);
    List<Document> fullDocs =
        treeType1Collection().aggregate(fullResult.getStageObjects()).into(new ArrayList<>());

    // WHEN 2: Paginated slices ($skip/$top) with $orderby=categoryId asc
    UrlResult page1Result =
        tested.parse(parseTreeType1Uri("$orderby=categoryId asc&$skip=0&$top=2"), context).get(0);
    UrlResult page2Result =
        tested.parse(parseTreeType1Uri("$orderby=categoryId asc&$skip=2&$top=2"), context).get(0);
    List<Document> page1Docs =
        treeType1Collection().aggregate(page1Result.getStageObjects()).into(new ArrayList<>());
    List<Document> page2Docs =
        treeType1Collection().aggregate(page2Result.getStageObjects()).into(new ArrayList<>());

    // WHEN 3: Absent $orderby -> default $sort { _id: -1 } before $skip=1&$top=2 -> [3, 2]
    UrlResult defaultSortResult = tested.parse(parseTreeType1Uri("$skip=1&$top=2"), context).get(0);
    List<Document> defaultSortDocs =
        treeType1Collection()
            .aggregate(defaultSortResult.getStageObjects())
            .into(new ArrayList<>());

    // THEN 1: Single merged $sort stage produces [2, 1, 4, 3]
    Assertions.assertEquals(
        List.of(new Document("$sort", new Document("categoryId", 1).append("_id", -1))),
        fullResult.getStageObjects());
    Assertions.assertEquals(
        List.of(2, 1, 4, 3), fullDocs.stream().map(doc -> doc.getInteger("_id")).toList());

    // THEN 2: Deterministic pagination across tied categoryId values
    Assertions.assertEquals(
        List.of(2, 1), page1Docs.stream().map(doc -> doc.getInteger("_id")).toList());
    Assertions.assertEquals(
        List.of(4, 3), page2Docs.stream().map(doc -> doc.getInteger("_id")).toList());

    // THEN 3: Default sort emitted when $orderby is absent
    Assertions.assertEquals(
        new Document("$sort", new Document("_id", -1)), defaultSortResult.getStageObjects().get(0));
    Assertions.assertEquals(
        List.of(3, 2), defaultSortDocs.stream().map(doc -> doc.getInteger("_id")).toList());
  }

  @Test
  public void shouldAmendOrderByWithTieBreakerInListCountFacetMode() throws Exception {
    // GIVEN: LIST_COUNT ($facet) mode with ORDERBY tie-breaker (_id: -1)
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST_COUNT)
            .addRootCustomAggregationPipelineEnricherAfter(
                OlingoOperatorType.ORDERBY, orderByTieBreakerEnricher(-1))
            .build();
    UrlParser tested = new UrlParser();

    // WHEN 1: With $orderby=categoryId asc&$skip=1&$top=2&$count=true
    // Ordered list is [2, 1, 4, 3] -> skip 1, top 2 yields [1, 4]; total count is 4
    UrlResult withOrderByResult =
        tested
            .parse(parseTreeType1Uri("$orderby=categoryId asc&$skip=1&$top=2&$count=true"), context)
            .get(0);
    List<Document> withOrderByDocs =
        treeType1Collection()
            .aggregate(withOrderByResult.getStageObjects())
            .into(new ArrayList<>());

    // WHEN 2: Without $orderby ($skip=1&$top=2&$count=true)
    // Default sort {_id: -1} -> [4, 3, 2, 1] -> skip 1, top 2 yields [3, 2]; total count is 4
    UrlResult withoutOrderByResult =
        tested.parse(parseTreeType1Uri("$skip=1&$top=2&$count=true"), context).get(0);
    List<Document> withoutOrderByDocs =
        treeType1Collection()
            .aggregate(withoutOrderByResult.getStageObjects())
            .into(new ArrayList<>());

    // THEN 1: $facet.list has single merged $sort and returns [1, 4]; $facet.count is intact (4)
    Document facetStage1 =
        ((Document) withOrderByResult.getStageObjects().get(0)).get("$facet", Document.class);
    List<Bson> facetListStages1 = facetStage1.getList(UrlResult.FACET_LIST_KEY, Bson.class);
    Assertions.assertEquals(3, facetListStages1.size());
    Assertions.assertEquals(
        new Document("$sort", new Document("categoryId", 1).append("_id", -1)),
        facetListStages1.get(0));

    Assertions.assertEquals(1, withOrderByDocs.size());
    Assertions.assertEquals(
        4,
        withOrderByDocs
            .get(0)
            .getList(UrlResult.FACET_COUNT_KEY, Document.class)
            .get(0)
            .getInteger("count"));
    Assertions.assertEquals(
        List.of(1, 4),
        withOrderByDocs.get(0).getList(UrlResult.FACET_LIST_KEY, Document.class).stream()
            .map(doc -> doc.getInteger("_id"))
            .toList());

    // THEN 2: Absent $orderby emits default $sort {_id: -1} inside $facet.list -> [3, 2], count=4
    Assertions.assertEquals(1, withoutOrderByDocs.size());
    Assertions.assertEquals(
        4,
        withoutOrderByDocs
            .get(0)
            .getList(UrlResult.FACET_COUNT_KEY, Document.class)
            .get(0)
            .getInteger("count"));
    Assertions.assertEquals(
        List.of(3, 2),
        withoutOrderByDocs.get(0).getList(UrlResult.FACET_LIST_KEY, Document.class).stream()
            .map(doc -> doc.getInteger("_id"))
            .toList());
  }

  @Test
  public void shouldAmendOrderByWithTieBreakerInsideExpandLookupInMongoDb() throws Exception {
    // GIVEN: treeType1 _id=1 has treeType2s: _id=1 (cat 1), _id=2 (cat 1), _id=3 (cat 2)
    // treeType1 _id=2 has treeType2s: _id=4 (cat 1), _id=5 (cat 1), _id=6 (cat 2)
    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST)
            .addExpandCustomAggregationPipelineEnricherAfter(
                OlingoOperatorType.ORDERBY, orderByTieBreakerEnricher(-1))
            .build();
    UrlParser tested = new UrlParser();

    // WHEN 1: $expand=treeType2s($orderby=categoryId asc) -> merged {categoryId: 1, _id: -1} -> [2,
    // 1, 3]
    UrlResult withOrderByResult =
        tested
            .parse(
                parseTreeType1Uri("$filter=_id eq 1&$expand=treeType2s($orderby=categoryId asc)"),
                context)
            .get(0);
    List<Document> withOrderByDocs =
        treeType1Collection()
            .aggregate(withOrderByResult.getStageObjects())
            .into(new ArrayList<>());

    // WHEN 2: $expand=treeType2s (no inner $orderby) -> default {_id: -1} -> [6, 5, 4]
    UrlResult withoutOrderByResult =
        tested.parse(parseTreeType1Uri("$filter=_id eq 2&$expand=treeType2s"), context).get(0);
    List<Document> withoutOrderByDocs =
        treeType1Collection()
            .aggregate(withoutOrderByResult.getStageObjects())
            .into(new ArrayList<>());

    // THEN 1: Single merged $sort inside $lookup.pipeline produces [2, 1, 3]
    Document lookupDoc1 =
        ((Document) withOrderByResult.getStageObjects().get(1)).get("$lookup", Document.class);
    Assertions.assertEquals(
        List.of(new Document("$sort", new Document("categoryId", 1).append("_id", -1))),
        lookupDoc1.getList("pipeline", Bson.class));
    Assertions.assertEquals(1, withOrderByDocs.size());
    Assertions.assertEquals(
        List.of(2, 1, 3),
        withOrderByDocs.get(0).getList("treeType2s", Document.class).stream()
            .map(doc -> doc.getInteger("_id"))
            .toList());

    // THEN 2: Default $sort {_id: -1} injected inside $lookup.pipeline produces [6, 5, 4]
    Assertions.assertEquals(1, withoutOrderByDocs.size());
    Assertions.assertEquals(
        List.of(6, 5, 4),
        withoutOrderByDocs.get(0).getList("treeType2s", Document.class).stream()
            .map(doc -> doc.getInteger("_id"))
            .toList());
  }

  @Test
  public void shouldExecuteStageAwareEnricherInspectingCurrentStagesModeAndFacadeInMongoDb()
      throws Exception {
    // GIVEN: Stage-aware enrichers inspecting getCurrentStages(), getUrlParserMode(), and
    // getEdmMongoContextFacade()
    EdmMongoContextFacade rootFacade = DefaultEdmMongoContextFacade.builder().build();
    AtomicBoolean facadeMatchedInFilter = new AtomicBoolean(false);
    AtomicBoolean matchStageObservedInOrderBy = new AtomicBoolean(false);

    UrlParserContext context =
        DefaultUrlParserContext.builder()
            .addMode(UrlParserMode.LIST, UrlParserMode.COUNT)
            .withEdmMongoContextFacade(rootFacade)
            .addRootCustomAggregationPipelineEnricherBefore(
                OlingoOperatorType.FILTER,
                (uriInfo, ctx) -> {
                  facadeMatchedInFilter.set(
                      ctx.getEdmMongoContextFacade().map(f -> f == rootFacade).orElse(false));
                  boolean hasMatchAlready =
                      ctx.getCurrentStages().stream()
                          .anyMatch(stage -> ((Document) stage).containsKey("$match"));
                  if (hasMatchAlready) {
                    return null;
                  }
                  return DefaultCustomOperatorResult.builder()
                      .withStageObjects(
                          List.of(new Document("$match", new Document("categoryId", 1))))
                      .build();
                })
            .addRootCustomAggregationPipelineEnricherAfter(
                OlingoOperatorType.ORDERBY,
                (uriInfo, ctx) -> {
                  boolean sawMatch =
                      ctx.getCurrentStages().stream()
                          .anyMatch(stage -> ((Document) stage).containsKey("$match"));
                  matchStageObservedInOrderBy.set(sawMatch);
                  if (ctx.getUrlParserMode().orElse(null) == UrlParserMode.LIST && sawMatch) {
                    return DefaultCustomOperatorResult.builder()
                        .withStageObjects(
                            List.of(
                                new Document(
                                    "$addFields",
                                    new Document("modeTag", ctx.getUrlParserMode().get().name()))))
                        .build();
                  }
                  return null;
                })
            .build();
    UrlParser tested = new UrlParser();

    // WHEN
    List<UrlResult> results = tested.parse(parseTreeType1Uri("$orderby=_id asc"), context);
    List<Document> listDocs =
        treeType1Collection().aggregate(results.get(0).getStageObjects()).into(new ArrayList<>());
    List<Document> countDocs =
        treeType1Collection().aggregate(results.get(1).getStageObjects()).into(new ArrayList<>());

    // THEN
    Assertions.assertTrue(facadeMatchedInFilter.get());
    Assertions.assertTrue(matchStageObservedInOrderBy.get());

    Assertions.assertEquals(2, listDocs.size());
    Assertions.assertEquals(
        List.of(1, 2), listDocs.stream().map(doc -> doc.getInteger("_id")).toList());
    Assertions.assertTrue(
        listDocs.stream().allMatch(doc -> "LIST".equals(doc.getString("modeTag"))));

    Assertions.assertEquals(1, countDocs.size());
    Assertions.assertEquals(2, countDocs.get(0).getInteger("count"));
  }
}
