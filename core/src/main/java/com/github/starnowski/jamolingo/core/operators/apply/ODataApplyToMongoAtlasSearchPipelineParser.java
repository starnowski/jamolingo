package com.github.starnowski.jamolingo.core.operators.apply;

import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchLookupParser;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchOptions;
import com.github.starnowski.jamolingo.core.operators.search.ODataSearchToMongoAtlasSearchParser;
import com.github.starnowski.jamolingo.core.operators.search.SearchOperatorResultForAtlasSearch;
import java.util.Collections;

/** ODataApplyToMongoAtlasSearchPipelineParser type. */
public class ODataApplyToMongoAtlasSearchPipelineParser
    implements ApplySearchToMongoPipelineParser {

  private final ODataSearchToMongoAtlasSearchParser atlasSearchParser;
  private final ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser;
  private final ODataSearchToMongoAtlasSearchOptions options;

  public ODataApplyToMongoAtlasSearchPipelineParser(
      ODataSearchToMongoAtlasSearchParser atlasSearchParser) {
    this(atlasSearchParser, null, null);
  }

  public ODataApplyToMongoAtlasSearchPipelineParser(
      ODataSearchToMongoAtlasSearchParser atlasSearchParser,
      ODataSearchToMongoAtlasSearchOptions options) {
    this(atlasSearchParser, null, options);
  }

  public ODataApplyToMongoAtlasSearchPipelineParser(
      ODataSearchToMongoAtlasSearchParser atlasSearchParser,
      ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser) {
    this(atlasSearchParser, lookupSearchParser, null);
  }

  public ODataApplyToMongoAtlasSearchPipelineParser(
      ODataSearchToMongoAtlasSearchParser atlasSearchParser,
      ODataSearchToMongoAtlasSearchLookupParser lookupSearchParser,
      ODataSearchToMongoAtlasSearchOptions options) {
    this.atlasSearchParser = atlasSearchParser;
    this.lookupSearchParser = lookupSearchParser;
    this.options = options;
  }

  /**
   * Parses the search apply item context into an ApplyOperatorResult delegating to the configured
   * MongoDB Atlas Search parser and attaching the resulting SearchOperatorResultForAtlasSearch in
   * nested operator results.
   *
   * @param context the search apply item context
   * @return the apply operator result with the delegated search result as a nested operator result
   * @throws IllegalArgumentException if no suitable Atlas Search parser is configured for the item
   *     position in the pipeline
   */
  @Override
  public ApplyOperatorResult parse(SearchApplyItemContext context) {
    ODataSearchToMongoAtlasSearchParser parserToUse;
    if (context.isFirstApplyItem()) {
      if (atlasSearchParser == null) {
        throw new IllegalArgumentException(
            "Atlas $search parser is not configured for the first stage in the pipeline.");
      }
      parserToUse = atlasSearchParser;
    } else {
      if (lookupSearchParser != null) {
        parserToUse = lookupSearchParser;
      } else if (atlasSearchParser instanceof ODataSearchToMongoAtlasSearchLookupParser) {
        parserToUse = atlasSearchParser;
      } else {
        throw new IllegalArgumentException(
            "Atlas $search must be the first stage in the pipeline.");
      }
    }
    SearchOperatorResultForAtlasSearch result =
        options != null
            ? parserToUse.parse(context.getSearch().getSearchOption(), options)
            : parserToUse.parse(context.getSearch().getSearchOption());
    return DefaultApplyOperatorResult.builder()
        .withStageObjects(result.getStageObjects())
        .withNestedOperatorResults(Collections.singletonList(result))
        .build();
  }
}
