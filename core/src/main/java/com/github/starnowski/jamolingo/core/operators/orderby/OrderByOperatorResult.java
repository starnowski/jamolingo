package com.github.starnowski.jamolingo.core.operators.orderby;

import com.github.starnowski.jamolingo.core.operators.OlingoOperatorResult;
import com.github.starnowski.jamolingo.core.operators.OlingoOperatorType;

/** Represents the result of processing an OData $orderby system query option. */
public interface OrderByOperatorResult extends OlingoOperatorResult {

  @Override
  default OlingoOperatorType getOperatorType() {
    return OlingoOperatorType.ORDERBY;
  }
}
