package com.github.starnowski.jamolingo.perf;

import java.util.List;

public interface ExplainAnalyzeLookupResult {

  List<LookUpStageIndexAnalyzeResult> getLookUpStagesIndexAnalyzeResults();

  interface LookUpStageIndexAnalyzeResult {
    ExplainAnalyzeResult.HasIndexValue getIndexValue();

    String getForeignCollection();

    String getLocalField();

    String getForeignField();

    String getAsField();

    String getStrategy();

    String getIndexName();
  }
}
