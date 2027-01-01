package com.github.starnowski.jamolingo.perf;

import com.github.starnowski.jamolingo.test.utils.MongoVersion;
import com.github.starnowski.jamolingo.test.utils.MongoVersionResolver;
import com.mongodb.client.MongoClient;
import jakarta.inject.Inject;

public abstract class AbstractTest {

  @Inject MongoClient mongoClient;

  protected MongoVersion getMongoVersion() {
    return MongoVersionResolver.resolve(mongoClient);
  }
}
