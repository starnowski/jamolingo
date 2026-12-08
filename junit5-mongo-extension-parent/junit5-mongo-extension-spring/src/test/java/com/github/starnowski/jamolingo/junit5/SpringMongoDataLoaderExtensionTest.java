package com.github.starnowski.jamolingo.junit5;

import com.mongodb.client.MongoClient;
import com.mongodb.client.model.IndexOptions;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

@SpringBootTest
@ExtendWith(SpringExtension.class)
public class SpringMongoDataLoaderExtensionTest {

  private static final String EXAMPLE_1_FILE_PATH = "bson/example1.json";
  private static final String EXAMPLE_2_FILE_PATH = "bson/example2.json";
  private static final String EXAMPLE_3_FILE_PATH = "bson/example3.json";
  private static final String EXAMPLE_4_FILE_PATH = "bson/example4.json";
  private static final String EXAMPLE_5_FILE_PATH = "bson/example5.json";
  private static final String EXAMPLE_6_FILE_PATH = "bson/example6.json";
  private static final String EXAMPLE_7_FILE_PATH = "bson/example7.json";
  private static final String EXAMPLE_8_FILE_PATH = "bson/example8.json";
  private static final String MULTI_EXAMPLE_FILE_PATH = "bson/multi_example.json";

  private static final String EXAMPLE_1 = "example1";
  private static final String EXAMPLE_2 = "example2";
  private static final String EXAMPLE_3 = "example3";
  private static final String EXAMPLE_4 = "example4";
  private static final String EXAMPLE_5 = "example5";
  private static final String EXAMPLE_6 = "example6";
  private static final String EXAMPLE_7 = "example7";
  private static final String EXAMPLE_8 = "example8";

  @Autowired private MongoClient mongoClient;

  public static Stream<Arguments> provideShouldClearCollections() {
    return Stream.of(
        Arguments.of(
            "clearFirstDatabaseFirstCollection",
            new HashSet<>(Arrays.asList(new MongoCollectionKey("first", "first"))),
            new HashSet<>(
                Arrays.asList(
                    new MongoCollectionKey("first", "second"),
                    new MongoCollectionKey("second", "first"),
                    new MongoCollectionKey("second", "second")))),
        Arguments.of(
            "clearFirstDatabaseSecondCollection",
            new HashSet<>(Arrays.asList(new MongoCollectionKey("first", "second"))),
            new HashSet<>(
                Arrays.asList(
                    new MongoCollectionKey("first", "first"),
                    new MongoCollectionKey("second", "first"),
                    new MongoCollectionKey("second", "second")))),
        Arguments.of(
            "clearSecondDatabaseFirstCollection",
            new HashSet<>(Arrays.asList(new MongoCollectionKey("second", "first"))),
            new HashSet<>(
                Arrays.asList(
                    new MongoCollectionKey("first", "first"),
                    new MongoCollectionKey("first", "second"),
                    new MongoCollectionKey("second", "second")))),
        Arguments.of(
            "clearSecondDatabaseSecondCollection",
            new HashSet<>(Arrays.asList(new MongoCollectionKey("second", "second"))),
            new HashSet<>(
                Arrays.asList(
                    new MongoCollectionKey("first", "first"),
                    new MongoCollectionKey("first", "second"),
                    new MongoCollectionKey("second", "first")))),
        Arguments.of(
            "clearSecondDatabaseFirstAndSecondCollection",
            new HashSet<>(
                Arrays.asList(
                    new MongoCollectionKey("second", "first"),
                    new MongoCollectionKey("second", "second"))),
            new HashSet<>(
                Arrays.asList(
                    new MongoCollectionKey("first", "first"),
                    new MongoCollectionKey("first", "second")))),
        Arguments.of(
            "clearFirstDatabaseFirstCollectionSecondDatabaseFirstCollection",
            new HashSet<>(
                Arrays.asList(
                    new MongoCollectionKey("first", "first"),
                    new MongoCollectionKey("second", "second"))),
            new HashSet<>(
                Arrays.asList(
                    new MongoCollectionKey("first", "second"),
                    new MongoCollectionKey("second", "first")))));
  }

  public static Stream<Arguments> provideShouldAddDocumentsIntoCollections() {
    return Stream.of(
        Arguments.of(
            "insertDataIntoCollectionsCase1",
            Map.of(
                new MongoCollectionKey("first", "first"),
                Set.of(EXAMPLE_1, EXAMPLE_2),
                new MongoCollectionKey("first", "second"),
                Set.of(EXAMPLE_2, EXAMPLE_3, EXAMPLE_4),
                new MongoCollectionKey("second", "first"),
                Set.of(EXAMPLE_3),
                new MongoCollectionKey("second", "second"),
                Set.of(EXAMPLE_5, EXAMPLE_6, EXAMPLE_7))),
        Arguments.of(
            "insertDataIntoCollectionsCase2",
            Map.of(
                new MongoCollectionKey("first", "first"),
                Set.of(EXAMPLE_1, EXAMPLE_8),
                new MongoCollectionKey("second", "second"),
                Set.of(EXAMPLE_5))),
        Arguments.of(
            "insertDataIntoCollectionsCase3",
            Map.of(
                new MongoCollectionKey("first", "second"),
                Set.of(EXAMPLE_2, EXAMPLE_3, EXAMPLE_4, EXAMPLE_5))),
        Arguments.of(
            "insertDataIntoCollectionsCase4",
            Map.of(
                new MongoCollectionKey("second", "first"),
                Set.of(EXAMPLE_6),
                new MongoCollectionKey("second", "second"),
                Set.of(EXAMPLE_7, EXAMPLE_8))),
        Arguments.of(
            "insertDataIntoCollectionsCase5",
            Map.of(
                new MongoCollectionKey("first", "first"),
                Set.of(EXAMPLE_1),
                new MongoCollectionKey("first", "second"),
                Set.of(EXAMPLE_2),
                new MongoCollectionKey("second", "first"),
                Set.of(EXAMPLE_3),
                new MongoCollectionKey("second", "second"),
                Set.of(EXAMPLE_4))),
        Arguments.of(
            "insertDataIntoCollectionsBatchMode",
            Map.of(
                new MongoCollectionKey("first", "first"),
                Set.of(EXAMPLE_1, EXAMPLE_2),
                new MongoCollectionKey("second", "second"),
                Set.of(EXAMPLE_5))),
        Arguments.of(
            "insertDataIntoCollectionsMultiBsonNonBatch",
            Map.of(new MongoCollectionKey("first", "first"), Set.of(EXAMPLE_1, EXAMPLE_8))),
        Arguments.of(
            "insertDataIntoCollectionsMultiBsonBatch",
            Map.of(new MongoCollectionKey("first", "first"), Set.of(EXAMPLE_1, EXAMPLE_8))),
        Arguments.of(
            "insertDataIntoCollectionsMultiBsonMixed",
            Map.of(
                new MongoCollectionKey("first", "first"),
                Set.of(EXAMPLE_1, EXAMPLE_2, EXAMPLE_8),
                new MongoCollectionKey("second", "second"),
                Set.of(EXAMPLE_1, EXAMPLE_8))),
        Arguments.of(
            "insertDataIntoCollectionsMultiBsonMixedBatch",
            Map.of(
                new MongoCollectionKey("first", "first"),
                Set.of(EXAMPLE_1, EXAMPLE_2, EXAMPLE_8))));
  }

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = MULTI_EXAMPLE_FILE_PATH)
      })
  private void insertDataIntoCollectionsMultiBsonNonBatch() {}

  @MongoSetup(
      batchInsertToCollection = true,
      mongoDocuments = {
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = MULTI_EXAMPLE_FILE_PATH)
      })
  private void insertDataIntoCollectionsMultiBsonBatch() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = MULTI_EXAMPLE_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = EXAMPLE_2_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "second",
            bsonFilePath = MULTI_EXAMPLE_FILE_PATH)
      })
  private void insertDataIntoCollectionsMultiBsonMixed() {}

  @MongoSetup(
      batchInsertToCollection = true,
      mongoDocuments = {
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = MULTI_EXAMPLE_FILE_PATH),
        @MongoDocument(database = "first", collection = "first", bsonFilePath = EXAMPLE_2_FILE_PATH)
      })
  private void insertDataIntoCollectionsMultiBsonMixedBatch() {}

  @MongoSetup(
      batchInsertToCollection = true,
      mongoDocuments = {
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = EXAMPLE_1_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = EXAMPLE_2_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "second",
            bsonFilePath = EXAMPLE_5_FILE_PATH)
      })
  private void insertDataIntoCollectionsBatchMode() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = EXAMPLE_1_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = EXAMPLE_2_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "second",
            bsonFilePath = EXAMPLE_2_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "second",
            bsonFilePath = EXAMPLE_3_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "second",
            bsonFilePath = EXAMPLE_4_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "first",
            bsonFilePath = EXAMPLE_3_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "second",
            bsonFilePath = EXAMPLE_5_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "second",
            bsonFilePath = EXAMPLE_6_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "second",
            bsonFilePath = EXAMPLE_7_FILE_PATH)
      })
  private void insertDataIntoCollectionsCase1() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = EXAMPLE_1_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = EXAMPLE_8_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "second",
            bsonFilePath = EXAMPLE_5_FILE_PATH)
      })
  private void insertDataIntoCollectionsCase2() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "first",
            collection = "second",
            bsonFilePath = EXAMPLE_2_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "second",
            bsonFilePath = EXAMPLE_3_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "second",
            bsonFilePath = EXAMPLE_4_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "second",
            bsonFilePath = EXAMPLE_5_FILE_PATH)
      })
  private void insertDataIntoCollectionsCase3() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "second",
            collection = "first",
            bsonFilePath = EXAMPLE_6_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "second",
            bsonFilePath = EXAMPLE_7_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "second",
            bsonFilePath = EXAMPLE_8_FILE_PATH)
      })
  private void insertDataIntoCollectionsCase4() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(
            database = "first",
            collection = "first",
            bsonFilePath = EXAMPLE_1_FILE_PATH),
        @MongoDocument(
            database = "first",
            collection = "second",
            bsonFilePath = EXAMPLE_2_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "first",
            bsonFilePath = EXAMPLE_3_FILE_PATH),
        @MongoDocument(
            database = "second",
            collection = "second",
            bsonFilePath = EXAMPLE_4_FILE_PATH)
      })
  private void insertDataIntoCollectionsCase5() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(database = "first", collection = "first", bsonFilePath = "")
      })
  private void clearFirstDatabaseFirstCollection() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(database = "first", collection = "second", bsonFilePath = "")
      })
  private void clearFirstDatabaseSecondCollection() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(database = "second", collection = "first", bsonFilePath = "")
      })
  private void clearSecondDatabaseFirstCollection() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(database = "second", collection = "second", bsonFilePath = "")
      })
  private void clearSecondDatabaseSecondCollection() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(database = "second", collection = "first", bsonFilePath = ""),
        @MongoDocument(database = "second", collection = "second", bsonFilePath = "")
      })
  private void clearSecondDatabaseFirstAndSecondCollection() {}

  @MongoSetup(
      mongoDocuments = {
        @MongoDocument(database = "first", collection = "first", bsonFilePath = ""),
        @MongoDocument(database = "second", collection = "second", bsonFilePath = "")
      })
  private void clearFirstDatabaseFirstCollectionSecondDatabaseFirstCollection() {}

  @MongoSetup(
      indexes = {
        @SearchIndex(
            database = "first",
            collection = "first",
            fieldName = "parent",
            indexName = "parent_index")
      })
  private void createSearchIndexWithCustomIndexName() {}

  @MongoSetup(
      indexes = {@SearchIndex(database = "first", collection = "first", fieldName = "parent")})
  private void createSearchIndexWithDefaultIndexName() {}

  @MongoSetup(
      indexes = {
        @SearchIndex(
            database = "first",
            collection = "first",
            fieldName = "parent",
            indexName = "   ")
      })
  private void createSearchIndexWithBlankIndexName() {}

  @MongoSetup(
      indexes = {
        @SearchIndex(
            database = "first",
            collection = "first",
            fieldName = "parent",
            indexValue = -1,
            indexName = "ignored_parent_index",
            indexOptionsSupplier = UniqueNamedIndexOptionsSupplier.class)
      })
  private void createSearchIndexPrioritizingOptionsSupplierOverIndexName() {}

  @MongoSetup(
      indexes = {
        @SearchIndex(
            database = "first",
            collection = "first",
            fieldName = "parent",
            indexValue = -1,
            indexName = "ignored_parent_index",
            indexOptionsSupplier = UniqueUnnamedIndexOptionsSupplier.class)
      })
  private void createSearchIndexPrioritizingUnnamedOptionsSupplierOverIndexName() {}

  @MongoSetup(
      indexes = {
        @SearchIndex(
            database = "first",
            collection = "first",
            bsonSupplier = CompoundBsonSupplier.class,
            indexName = "compound_custom_index")
      })
  private void createCompoundSearchIndexWithCustomIndexName() {}

  public static Stream<Arguments> provideShouldCreateSearchIndexWithExpectedName() {
    return Stream.of(
        Arguments.of(
            "createSearchIndexWithCustomIndexName",
            "parent_index",
            new Document("parent", 1),
            false),
        Arguments.of(
            "createSearchIndexWithDefaultIndexName", "parent_1", new Document("parent", 1), false),
        Arguments.of(
            "createSearchIndexWithBlankIndexName", "parent_1", new Document("parent", 1), false),
        Arguments.of(
            "createSearchIndexPrioritizingOptionsSupplierOverIndexName",
            "supplier_unique_idx",
            new Document("parent", -1),
            true),
        Arguments.of(
            "createSearchIndexPrioritizingUnnamedOptionsSupplierOverIndexName",
            "parent_-1",
            new Document("parent", -1),
            true),
        Arguments.of(
            "createCompoundSearchIndexWithCustomIndexName",
            "compound_custom_index",
            new Document("firstKey", 1).append("secondKey", -1),
            false));
  }

  private void insertDocuments(MongoClient client) {
    client.getDatabase("first").getCollection("first").insertOne(new Document("key", "value"));
    client.getDatabase("first").getCollection("second").insertOne(new Document("key", "value"));
    client.getDatabase("second").getCollection("first").insertOne(new Document("key", "value"));
    client.getDatabase("second").getCollection("second").insertOne(new Document("key", "value"));
  }

  private void clearAllCollections(MongoClient client) {
    client.getDatabase("first").getCollection("first").deleteMany(new Document());
    client.getDatabase("first").getCollection("second").deleteMany(new Document());
    client.getDatabase("second").getCollection("first").deleteMany(new Document());
    client.getDatabase("second").getCollection("second").deleteMany(new Document());
  }

  private long countDocuments(MongoClient client, String database, String collection) {
    return client.getDatabase(database).getCollection(collection).countDocuments();
  }

  private void assertDocumentsExist(
      MongoClient client,
      String database,
      String collection,
      String propertyName,
      String... expectedValues) {
    List<String> actualValues = new ArrayList<>();
    client
        .getDatabase(database)
        .getCollection(collection)
        .find()
        .map(document -> document.getString(propertyName))
        .forEach(actualValues::add);

    List<String> expectedValuesList = Arrays.asList(expectedValues);
    Assertions.assertTrue(
        actualValues.containsAll(expectedValuesList),
        String.format(
            "Expected values %s not found in actual values %s for collection %s.%s",
            expectedValuesList, actualValues, database, collection));
  }

  @ParameterizedTest
  @MethodSource("provideShouldClearCollections")
  public void shouldClearCollections(
      String testMethod,
      Set<MongoCollectionKey> expectedEmptyCollections,
      Set<MongoCollectionKey> expectedNoneEmptyCollections)
      throws IllegalAccessException, NoSuchMethodException {
    // GIVEN
    clearAllCollections(mongoClient);
    insertDocuments(mongoClient);
    SpringMongoDataLoaderExtension tested =
        new SpringMongoDataLoaderExtension() {
          @Override
          protected MongoClient resolveMongoClient() {
            return mongoClient;
          }
        };
    ExtensionContext extensionContext = Mockito.mock(ExtensionContext.class);
    Mockito.when(extensionContext.getRequiredTestClass()).thenAnswer(invocation -> this.getClass());
    Mockito.when(extensionContext.getTestMethod())
        .thenReturn(Optional.of(this.getClass().getDeclaredMethod(testMethod)));

    // WHEN
    tested.beforeEach(extensionContext);

    // THEN
    for (MongoCollectionKey collection : expectedEmptyCollections) {
      Assertions.assertEquals(
          0,
          countDocuments(mongoClient, collection.getDatabase(), collection.getCollection()),
          String.format(
              "Collection %s.%s should be empty",
              collection.getDatabase(), collection.getCollection()));
    }
    for (MongoCollectionKey collection : expectedNoneEmptyCollections) {
      Assertions.assertEquals(
          1,
          countDocuments(mongoClient, collection.getDatabase(), collection.getCollection()),
          String.format(
              "Collection %s.%s should not be empty",
              collection.getDatabase(), collection.getCollection()));
    }
  }

  @ParameterizedTest
  @MethodSource("provideShouldAddDocumentsIntoCollections")
  public void shouldAddDocumentsIntoCollections(
      String testMethod, Map<MongoCollectionKey, Set<String>> expectedCollectionsContent)
      throws IllegalAccessException, NoSuchMethodException {
    // GIVEN
    clearAllCollections(mongoClient);
    SpringMongoDataLoaderExtension tested =
        new SpringMongoDataLoaderExtension() {
          @Override
          protected MongoClient resolveMongoClient() {
            return mongoClient;
          }
        };
    ExtensionContext extensionContext = Mockito.mock(ExtensionContext.class);
    Mockito.when(extensionContext.getRequiredTestClass()).thenAnswer(invocation -> this.getClass());
    Mockito.when(extensionContext.getTestMethod())
        .thenReturn(Optional.of(this.getClass().getDeclaredMethod(testMethod)));

    // WHEN
    tested.beforeEach(extensionContext);

    // THEN
    for (Map.Entry<MongoCollectionKey, Set<String>> entry : expectedCollectionsContent.entrySet()) {
      Assertions.assertEquals(
          entry.getValue().size(),
          countDocuments(mongoClient, entry.getKey().getDatabase(), entry.getKey().getCollection()),
          String.format(
              "Collection %s.%s should have %d documents",
              entry.getKey().getDatabase(),
              entry.getKey().getCollection(),
              entry.getValue().size()));
      assertDocumentsExist(
          mongoClient,
          entry.getKey().getDatabase(),
          entry.getKey().getCollection(),
          "stringKey",
          entry.getValue().toArray(new String[0]));
    }
  }

  @ParameterizedTest
  @MethodSource("provideShouldCreateSearchIndexWithExpectedName")
  public void shouldCreateSearchIndexWithExpectedName(
      String testMethod, String expectedIndexName, Document expectedKey, boolean expectedUnique)
      throws IllegalAccessException, NoSuchMethodException {
    // GIVEN
    clearAllCollections(mongoClient);
    SpringMongoDataLoaderExtension tested =
        new SpringMongoDataLoaderExtension() {
          @Override
          protected MongoClient resolveMongoClient() {
            return mongoClient;
          }
        };
    ExtensionContext extensionContext = Mockito.mock(ExtensionContext.class);
    Mockito.when(extensionContext.getRequiredTestClass()).thenAnswer(invocation -> this.getClass());
    Mockito.when(extensionContext.getTestMethod())
        .thenReturn(Optional.of(this.getClass().getDeclaredMethod(testMethod)));

    // WHEN
    tested.beforeEach(extensionContext);

    // THEN
    List<Document> indexes = new ArrayList<>();
    mongoClient.getDatabase("first").getCollection("first").listIndexes().forEach(indexes::add);
    Document matchedIndex =
        indexes.stream()
            .filter(doc -> expectedIndexName.equals(doc.getString("name")))
            .findFirst()
            .orElse(null);

    Assertions.assertNotNull(
        matchedIndex,
        String.format("Expected index '%s' not found in %s", expectedIndexName, indexes));
    Assertions.assertEquals(expectedKey, matchedIndex.get("key", Document.class));
    Assertions.assertEquals(expectedUnique, Boolean.TRUE.equals(matchedIndex.getBoolean("unique")));
  }

  public static class CompoundBsonSupplier implements Supplier<Bson> {
    public CompoundBsonSupplier() {}

    @Override
    public Bson get() {
      return new Document("firstKey", 1).append("secondKey", -1);
    }
  }

  public static class UniqueNamedIndexOptionsSupplier implements Supplier<IndexOptions> {
    public UniqueNamedIndexOptionsSupplier() {}

    @Override
    public IndexOptions get() {
      return new IndexOptions().name("supplier_unique_idx").unique(true);
    }
  }

  public static class UniqueUnnamedIndexOptionsSupplier implements Supplier<IndexOptions> {
    public UniqueUnnamedIndexOptionsSupplier() {}

    @Override
    public IndexOptions get() {
      return new IndexOptions().unique(true);
    }
  }

  @Configuration
  @SpringBootApplication
  static class TestConfig {}
}
