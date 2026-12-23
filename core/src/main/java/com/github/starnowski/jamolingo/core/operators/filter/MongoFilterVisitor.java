package com.github.starnowski.jamolingo.core.operators.filter;

import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver;
import com.github.starnowski.jamolingo.core.context.MongoPathResolution;
import com.github.starnowski.jamolingo.core.operators.NavigationPropertyExtractor;
import com.github.starnowski.jamolingo.core.operators.UsedNavigationProperty;
import java.util.*;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.olingo.commons.api.edm.*;
import org.apache.olingo.server.api.ODataApplicationException;
import org.apache.olingo.server.api.uri.*;
import org.apache.olingo.server.api.uri.queryoption.expression.*;
import org.bson.BsonDocument;
import org.bson.BsonValue;
import org.bson.Document;
import org.bson.conversions.Bson;

/** Expression visitor that converts OData filter expressions into MongoDB BSON documents. */
public class MongoFilterVisitor implements ExpressionVisitor<Bson> {

  public static final String CUSTOM_LITERAL_VALUE_PROPERTY = "$odata.literal";
  public static final String ODATA_MEMBER_PROPERTY = "$odata.member";
  public static final String ODATA_MEMBER_EDM_PROPERTY = "$odata.member.edm.property";
  public static final String ODATA_MEMBER_TYPE_PROPERTY = "$odata.member.type";
  public static final String ODATA_MEMBER_LAMBDA_ROOT_PROPERTY =
      "$odata.member.lambda.root.property";
  public static final String ODATA_MEMBER_IS_LAMBDA_PROPERTY = "$odata.member.lambda.is.lambda";
  public static final String ODATA_BSON_WRAPPER_PROPERTIES = "$odata.bson.wrapper.properties";
  public static final String ODATA_BSON_WRAPPER_ORIGINAL = "$odata.bson.wrapper.original";
  public static final String ODATA_MEMBER_MONGO_FIELD_REFERENCE =
      "$odata.member.mongo.field.reference";
  public static final String ODATA_MEMBER_MONGO_FIELD_FULL_PATH =
      "$odata.member.mongo.field.full.path";
  private final EdmPropertyMongoPathResolver edmPropertyMongoPathResolver;
  private final MongoFilterVisitorContext context;
  private final MongoFilterVisitorCommonContext mongoFilterVisitorCommonContext;

  private final Set<String> usedMongoDBProperties = new HashSet<>();
  private final Set<UsedNavigationProperty> usedNavigationProperties = new LinkedHashSet<>();

  /**
   * Returns the set of MongoDB properties used in the filter expression.
   *
   * @return the set of used properties
   */
  public Set<String> getUsedMongoDBProperties() {
    return Collections.unmodifiableSet(usedMongoDBProperties);
  }

  /**
   * Returns the set of navigation properties used in the filter expression.
   *
   * @return the set of used navigation properties
   */
  public Set<UsedNavigationProperty> getUsedNavigationProperties() {
    return Collections.unmodifiableSet(usedNavigationProperties);
  }

  private void addUsedMongoDBProperty(String property) {
    this.usedMongoDBProperties.add(property);
  }

  private void addUsedMongoDBProperties(Set<String> properties) {
    this.usedMongoDBProperties.addAll(properties);
  }

  private void addUsedNavigationProperties(Collection<UsedNavigationProperty> properties) {
    if (properties != null) {
      this.usedNavigationProperties.addAll(properties);
    }
  }

  private Bson bsonWrapper(Bson bson, BsonWrapperProperties properties) {
    return new Document(ODATA_BSON_WRAPPER_ORIGINAL, bson)
        .append(ODATA_BSON_WRAPPER_PROPERTIES, properties);
  }

  /**
   * Checks if the given BSON is a wrapper containing additional metadata.
   *
   * @param bson the BSON to check
   * @return true if it is a wrapper, false otherwise
   */
  public static boolean isBsonWrapper(Bson bson) {
    if (bson instanceof Document) {
      Document doc = (Document) bson;
      return doc.containsKey(ODATA_BSON_WRAPPER_ORIGINAL)
          && doc.containsKey(ODATA_BSON_WRAPPER_PROPERTIES);
    }
    return false;
  }

  /**
   * Unwraps the given BSON if it is a wrapper.
   *
   * @param bson the BSON to unwrap
   * @return the original BSON
   */
  public static Bson unwrapWrapperIfNeeded(Bson bson) {
    if (isBsonWrapper(bson)) {
      Document doc = (Document) bson;
      return (Bson) doc.get(ODATA_BSON_WRAPPER_ORIGINAL);
    }
    return bson;
  }

  /**
   * Extracts the wrapper properties from the given BSON.
   *
   * @param bson the BSON wrapper
   * @return the wrapper properties, or null if not a wrapper
   */
  public static BsonWrapperProperties extractBsonWrapperProperties(Bson bson) {
    if (isBsonWrapper(bson)) {
      return (BsonWrapperProperties) ((Document) bson).get(ODATA_BSON_WRAPPER_PROPERTIES);
    }
    return null;
  }

  /** Properties for the BSON wrapper. */
  public static final class BsonWrapperProperties {
    private final BinaryOperatorKind binaryOperator;

    /**
     * Returns the method kind associated with the expression.
     *
     * @return the method kind
     */
    public MethodKind getMethodKind() {
      return methodKind;
    }

    private final MethodKind methodKind;

    /**
     * Returns the binary operator kind associated with the expression.
     *
     * @return the binary operator kind
     */
    public BinaryOperatorKind getBinaryOperator() {
      return binaryOperator;
    }

    /**
     * Creates new wrapper properties.
     *
     * @param binaryOperator the binary operator
     * @param methodKind the method kind
     */
    public BsonWrapperProperties(BinaryOperatorKind binaryOperator, MethodKind methodKind) {
      this.binaryOperator = binaryOperator;
      this.methodKind = methodKind;
    }

    @Override
    /** equals method. */
    public boolean equals(Object o) {
      if (this == o) return true;
      if (o == null || getClass() != o.getClass()) return false;
      BsonWrapperProperties that = (BsonWrapperProperties) o;
      return binaryOperator == that.binaryOperator;
    }

    @Override
    /** hashCode method. */
    public int hashCode() {
      return Objects.hash(binaryOperator);
    }

    @Override
    /** toString method. */
    public String toString() {
      return "BsonWrapperProperties{" + "binaryOperator=" + binaryOperator + '}';
    }

    /**
     * Creates a new builder for BsonWrapperProperties.
     *
     * @return the builder
     */
    public static BsonWrapperPropertiesBuilder builder() {
      return new BsonWrapperPropertiesBuilder();
    }

    /** Builder for BsonWrapperProperties. */
    public static class BsonWrapperPropertiesBuilder {
      private BinaryOperatorKind binaryOperator;

      /**
       * Sets the method kind.
       *
       * @param methodKind the method kind
       * @return the builder
       */
      public BsonWrapperPropertiesBuilder withMethodKind(MethodKind methodKind) {
        this.methodKind = methodKind;
        return this;
      }

      private MethodKind methodKind;

      /**
       * Sets the binary operator kind.
       *
       * @param binaryOperator the binary operator kind
       * @return the builder
       */
      public BsonWrapperPropertiesBuilder withBinaryOperator(BinaryOperatorKind binaryOperator) {
        this.binaryOperator = binaryOperator;
        return this;
      }

      /**
       * Builds the BsonWrapperProperties.
       *
       * @return the wrapper properties
       */
      public BsonWrapperProperties build() {
        return new BsonWrapperProperties(binaryOperator, methodKind);
      }
    }
  }

  /**
   * Creates a new visitor with the specified context.
   *
   * @param edmPropertyMongoPathResolver the path resolver
   * @param commonContext the visitor context
   */
  public MongoFilterVisitor(
      EdmPropertyMongoPathResolver edmPropertyMongoPathResolver,
      MongoFilterVisitorCommonContext commonContext) {
    this(
        edmPropertyMongoPathResolver,
        MongoFilterVisitorContext.builder().isRootContext(true).build(),
        commonContext);
  }

  /**
   * Creates a new visitor with the specified contexts.
   *
   * @param edmPropertyMongoPathResolver the path resolver
   * @param context the visitor context
   * @param mongoFilterVisitorCommonContext the common visitor context
   */
  public MongoFilterVisitor(
      EdmPropertyMongoPathResolver edmPropertyMongoPathResolver,
      MongoFilterVisitorContext context,
      MongoFilterVisitorCommonContext mongoFilterVisitorCommonContext) {
    this.edmPropertyMongoPathResolver = edmPropertyMongoPathResolver;
    this.context = context;
    this.mongoFilterVisitorCommonContext = mongoFilterVisitorCommonContext;
  }

  /**
   * Creates a literal document.
   *
   * @param value the literal value
   * @return the literal document
   */
  public static Document literal(Object value) {
    return new Document(CUSTOM_LITERAL_VALUE_PROPERTY, value);
  }

  private static String extractFieldName(Member member) {
    return extractFieldName(member, 0);
  }

  private static String extractFieldName(Member member, int startIndex) {
    StringBuilder field = new StringBuilder();
    Iterator<UriResource> it =
        member
            .getResourcePath()
            .getUriResourceParts()
            .subList(startIndex, member.getResourcePath().getUriResourceParts().size())
            .iterator();
    boolean nested = false;
    while (it.hasNext()) {
      UriResource property = it.next();
      if (property instanceof UriResourceLambdaVariable) {
        continue;
      }
      if (property instanceof UriResourcePrimitiveProperty
          || property instanceof UriResourceComplexProperty) {
        UriResourceProperty uiProperty = (UriResourceProperty) property;
        if (nested) {
          field.append(".");
        }
        field.append(uiProperty.getProperty().getName());
      } else if (property instanceof UriResourceNavigation) {
        UriResourceNavigation uiNavigation = (UriResourceNavigation) property;
        if (nested) {
          field.append(".");
        }
        field.append(uiNavigation.getProperty().getName());
      } else {
        break;
      }
      nested = true;
    }
    return field.toString();
  }

  // --- Literals ---
  @Override
  public Bson visitLiteral(Literal literal) {
    return this.mongoFilterVisitorCommonContext.literalToBsonConverter().convert(literal);
  }

  // --- Members (fields) ---
  @Override
  public Bson visitMember(Member member) {
    if (member.getResourcePath().getUriResourceParts().size() == 1) {
      String field = extractFieldName(member);
      if (member.getResourcePath().getUriResourceParts().get(0)
          instanceof UriResourceLambdaVariable) {
        UriResourceLambdaVariable variable =
            (UriResourceLambdaVariable) member.getResourcePath().getUriResourceParts().get(0);
        if ((this.context.isLambdaAnyContext() || this.context.isLambdaAllContext())
            && this.context.getLambdaVariableAliases().containsKey(variable.getVariableName())) {
          if (this.context.isExprMode()) {
            String lambdaField =
                this.context
                    .getLambdaVariableAliases()
                    .get(variable.getVariableName())
                    .getBson()
                    .toBsonDocument()
                    .get(ODATA_MEMBER_PROPERTY)
                    .asString()
                    .getValue();
            addUsedMongoDBProperty(prepareProperty(field, member).getMongoFullPath());
            return prepareMemberDocument("$$" + variable.getVariableName(), variable.getType());
          }
          addUsedMongoDBProperty(prepareProperty(field, member).getMongoFullPath());
          return prepareWrappedMemberDocumentForLambda(
              this.context.getLambdaVariableAliases().get(variable.getVariableName()).getBson());
        }
        return prepareMemberDocument(field, variable.getType());
      } else {
        addUsedMongoDBProperty(prepareProperty(field, member).getMongoFullPath());
        return prepareMemberDocument(field, member);
      }
    } else if (member.getResourcePath().getUriResourceParts().get(0)
        instanceof UriResourceLambdaVariable) {
      UriResourceLambdaVariable variable =
          (UriResourceLambdaVariable) member.getResourcePath().getUriResourceParts().get(0);
      if (!variable.getVariableName().equals(this.context.lastLambdaVariable())
          && !this.context.isExprMode()) {
        throw new ExpressionOperantRequiredException(
            "variable name is different than the last lambda variable");
      }
      String field = extractFieldName(member, 1);
      EdmType fieldType = null;
      UriResource lastPart =
          member
              .getResourcePath()
              .getUriResourceParts()
              .get(member.getResourcePath().getUriResourceParts().size() - 1);
      if (lastPart instanceof UriResourceProperty) {
        fieldType = ((UriResourceProperty) lastPart).getType();
      } else if (lastPart instanceof UriResourceNavigation) {
        fieldType = ((UriResourceNavigation) lastPart).getType();
      } else {
        List<UriResource> tmpList =
            member.getResourcePath().getUriResourceParts().stream()
                .filter(u -> u instanceof UriResourceProperty || u instanceof UriResourceNavigation)
                .toList();
        if (!tmpList.isEmpty()) {
          UriResource lastTyped = tmpList.get(tmpList.size() - 1);
          fieldType =
              lastTyped instanceof UriResourceProperty
                  ? ((UriResourceProperty) lastTyped).getType()
                  : ((UriResourceNavigation) lastTyped).getType();
        }
      }
      if ((this.context.isLambdaAnyContext() || this.context.isLambdaAllContext())
          && this.context.getLambdaVariableAliases().containsKey(variable.getVariableName())) {
        String rootPath =
            this.context
                .getLambdaVariableAliases()
                .get(variable.getVariableName())
                .getBson()
                .toBsonDocument()
                .get(ODATA_MEMBER_PROPERTY)
                .asString()
                .getValue();
        // Checking if another lambda is beaing used
        UriResource last =
            member
                .getResourcePath()
                .getUriResourceParts()
                .get(member.getResourcePath().getUriResourceParts().size() - 1);
        if (last instanceof UriResourceLambdaAny) {
          UriResourceLambdaAny any = (UriResourceLambdaAny) last;
          return getBsonForUriResourceLambdaAny(
              member,
              any,
              prepareProperty(field, member),
              !this.context.isExprMode(),
              this.context.isExprMode(),
              variable.getVariableName());
        } else if (last instanceof UriResourceLambdaAll) {
          UriResourceLambdaAll all = (UriResourceLambdaAll) last;
          return getBsonForUriResourceLambdaAll(
              member,
              all,
              prepareProperty(field, member),
              !this.context.isExprMode(),
              this.context.isExprMode());
        } else if (last instanceof UriResourceCount) {
          PropertyContext propertyContext = prepareProperty(field, member);
          addUsedMongoDBProperty(propertyContext.getMongoFullPath());
          return prepareCollectionSize(
              "$$" + variable.getVariableName() + "." + propertyContext.getMongoField(),
              this.context.isExprMode());
        }
        addUsedMongoDBProperty(prepareProperty(field, member).getMongoFullPath());
        if (this.context.isExprMode()) {
          PropertyContext propertyContext = prepareProperty(field, member);
          return prepareMemberDocument(
              "$$" + variable.getVariableName() + "." + propertyContext.getMongoField(), fieldType);
        }

        if (this.context.isElementMatchContext()) {
          return prepareMemberDocumentForLambda(
              prepareProperty(field, member), fieldType, rootPath);
        }
        return prepareMemberDocument(rootPath + "." + field, fieldType);
      }
      return prepareMemberDocument(field, fieldType);
    } else {
      UriResource last =
          member
              .getResourcePath()
              .getUriResourceParts()
              .get(member.getResourcePath().getUriResourceParts().size() - 1);
      if (last instanceof UriResourceLambdaAny) {
        UriResourceLambdaAny any = (UriResourceLambdaAny) last;
        String field = extractFieldName(member);
        // TODO Pass full field object
        return getBsonForUriResourceLambdaAny(member, any, prepareProperty(field, member));
      } else if (last instanceof UriResourceLambdaAll) {
        UriResourceLambdaAll all = (UriResourceLambdaAll) last;
        String field = extractFieldName(member);
        return getBsonForUriResourceLambdaAll(member, all, prepareProperty(field, member));
      } else if (last instanceof UriResourceCount) {
        if (!this.context.isExprMode() && !this.context.isRootContext()) {
          throw new ExpressionOperantRequiredException("$count required at root level");
        }
        String field = extractFieldName(member);
        PropertyContext propertyContext = prepareProperty(field, member);
        addUsedMongoDBProperty(propertyContext.getMongoFullPath());
        return prepareCollectionSize("$" + propertyContext.getMongoField(), true);
      }
    }
    String field = extractFieldName(member);
    addUsedMongoDBProperty(prepareProperty(field, member).getMongoFullPath());
    return prepareMemberDocument(field, member);
  }

  private Bson prepareCollectionSize(String field, boolean nestedExpr) {
    Document innerDocument =
        new Document("$size", new Document("$ifNull", Arrays.asList(field, List.of())));
    return nestedExpr ? innerDocument : new Document("$expr", innerDocument);
  }

  private LinkedHashMap<String, LambdaLeaf> prepareMapOfLambadaVariableAliases(
      String newLambadaVariable,
      Bson value,
      LambdaType lambdaType,
      ElementMatchContext elementMatchContext) {
    LinkedHashMap<String, LambdaLeaf> result;
    if (this.context.getLambdaVariableAliases() != null
        && !this.context.getLambdaVariableAliases().isEmpty()) {
      result = new LinkedHashMap<>(this.context.getLambdaVariableAliases());
    } else {
      result = new LinkedHashMap<>();
    }
    if (newLambadaVariable != null) {
      result.put(newLambadaVariable, new LambdaLeaf(value, lambdaType, elementMatchContext));
    }
    return result;
  }

  private Bson getBsonForUriResourceLambdaAll(
      Member member,
      UriResourceLambdaAll all,
      PropertyContext propertyContext,
      boolean rethrowExprRequireException,
      boolean expressionOperantRequiredExceptionThrown) {
    boolean multipleElementMatchOperantRequiredExceptionThrown = false;
    boolean allVariantTested = false;
    boolean nestedExpression = expressionOperantRequiredExceptionThrown;
    MongoFilterVisitor visitor =
        new MongoFilterVisitor(
            edmPropertyMongoPathResolver,
            MongoFilterVisitorContext.builder()
                .lambdaVariableAliases(
                    prepareMapOfLambadaVariableAliases(
                        all.getLambdaVariable(),
                        prepareMemberDocument(propertyContext.getMongoField(), member),
                        LambdaType.ALL,
                        new ElementMatchContext(
                            propertyContext.getMongoField(),
                            multipleElementMatchOperantRequiredExceptionThrown)))
                .isLambdaAllContext(true)
                .isExprMode(expressionOperantRequiredExceptionThrown)
                .elementMatchContext(
                    new ElementMatchContext(
                        propertyContext.getMongoField(),
                        multipleElementMatchOperantRequiredExceptionThrown))
                .build(),
            this.mongoFilterVisitorCommonContext);
    Supplier<Bson> function =
        () -> {
          Bson innerObject =
              unwrapWrapperIfNeeded(
                  visitor.visitLambdaExpression(
                      "ALL", all.getLambdaVariable(), all.getExpression()));
          this.addUsedMongoDBProperties(visitor.getUsedMongoDBProperties());
          this.addUsedNavigationProperties(visitor.getUsedNavigationProperties());
          return visitor.context.isExprMode()
              ? visitor.prepareExprDocumentForAllLambdaWithExpr(
                  innerObject,
                  propertyContext.getMongoField(),
                  all.getLambdaVariable(),
                  nestedExpression)
              : visitor.prepareElementMatchDocumentForAllLambda(
                  innerObject, propertyContext.getMongoField(), false);
        };
    while (!allVariantTested) {
      try {
        allVariantTested =
            expressionOperantRequiredExceptionThrown
                && multipleElementMatchOperantRequiredExceptionThrown;
        return function.get();
      } catch (ExpressionOperantRequiredException ex) {
        if (rethrowExprRequireException) {
          throw new ExpressionOperantRequiredException(
              "ExpressionOperantRequiredException requires to rethrown for the ALL lambda", ex);
        }
        expressionOperantRequiredExceptionThrown = true;
        function =
            () -> {
              MongoFilterVisitor innerMongoFilterVisitor =
                  new MongoFilterVisitor(
                      edmPropertyMongoPathResolver,
                      MongoFilterVisitorContext.builder()
                          .lambdaVariableAliases(
                              prepareMapOfLambadaVariableAliases(
                                  all.getLambdaVariable(),
                                  prepareMemberDocument(propertyContext.getMongoField(), member),
                                  LambdaType.ALL,
                                  null))
                          .isLambdaAllContext(true)
                          .isExprMode(true)
                          .build(),
                      this.mongoFilterVisitorCommonContext);
              Bson innerObject =
                  unwrapWrapperIfNeeded(
                      innerMongoFilterVisitor.visitLambdaExpression(
                          "ALL", all.getLambdaVariable(), all.getExpression()));
              this.addUsedMongoDBProperties(innerMongoFilterVisitor.getUsedMongoDBProperties());
              this.addUsedNavigationProperties(
                  innerMongoFilterVisitor.getUsedNavigationProperties());
              return prepareExprDocumentForAllLambdaWithExpr(
                  innerObject,
                  propertyContext.getMongoField(),
                  all.getLambdaVariable(),
                  nestedExpression);
            };
      } catch (ElementMatchOperantRequiredException ex) {
        MongoFilterVisitor innerMongoFilterVisitor =
            new MongoFilterVisitor(
                edmPropertyMongoPathResolver,
                MongoFilterVisitorContext.builder()
                    .lambdaVariableAliases(
                        prepareMapOfLambadaVariableAliases(
                            all.getLambdaVariable(),
                            prepareMemberDocument(propertyContext.getMongoField(), member),
                            LambdaType.ALL,
                            new ElementMatchContext(
                                propertyContext.getMongoField(),
                                multipleElementMatchOperantRequiredExceptionThrown)))
                    .isLambdaAllContext(true)
                    .isExprMode(expressionOperantRequiredExceptionThrown)
                    .elementMatchContext(
                        new ElementMatchContext(
                            propertyContext.getMongoField(),
                            multipleElementMatchOperantRequiredExceptionThrown))
                    .build(),
                this.mongoFilterVisitorCommonContext);
        function =
            () -> {
              Bson innerObject =
                  unwrapWrapperIfNeeded(
                      innerMongoFilterVisitor.visitLambdaExpression(
                          "ALL", all.getLambdaVariable(), all.getExpression()));
              this.addUsedMongoDBProperties(innerMongoFilterVisitor.getUsedMongoDBProperties());
              this.addUsedNavigationProperties(
                  innerMongoFilterVisitor.getUsedNavigationProperties());
              return innerMongoFilterVisitor.context.isExprMode()
                  ? prepareExprDocumentForAllLambdaWithExpr(
                      innerObject,
                      propertyContext.getMongoField(),
                      all.getLambdaVariable(),
                      nestedExpression)
                  : prepareElementMatchDocumentForAllLambda(
                      innerObject, propertyContext.getMongoField(), false);
            };
      } catch (MultipleElementMatchOperantRequiredException ex) {
        multipleElementMatchOperantRequiredExceptionThrown = true;
        MongoFilterVisitor innerMongoFilterVisitor =
            new MongoFilterVisitor(
                edmPropertyMongoPathResolver,
                MongoFilterVisitorContext.builder()
                    .lambdaVariableAliases(
                        prepareMapOfLambadaVariableAliases(
                            all.getLambdaVariable(),
                            prepareMemberDocument(propertyContext.getMongoField(), member),
                            LambdaType.ALL,
                            new ElementMatchContext(
                                propertyContext.getMongoField(),
                                multipleElementMatchOperantRequiredExceptionThrown)))
                    .isLambdaAllContext(true)
                    .isExprMode(expressionOperantRequiredExceptionThrown)
                    .elementMatchContext(
                        new ElementMatchContext(
                            propertyContext.getMongoField(),
                            multipleElementMatchOperantRequiredExceptionThrown))
                    .build(),
                this.mongoFilterVisitorCommonContext);
        function =
            () -> {
              Bson innerObject =
                  unwrapWrapperIfNeeded(
                      innerMongoFilterVisitor.visitLambdaExpression(
                          "ALL", all.getLambdaVariable(), all.getExpression()));
              this.addUsedMongoDBProperties(innerMongoFilterVisitor.getUsedMongoDBProperties());
              this.addUsedNavigationProperties(
                  innerMongoFilterVisitor.getUsedNavigationProperties());
              return innerMongoFilterVisitor.context.isExprMode()
                  ? innerMongoFilterVisitor.prepareExprDocumentForAllLambdaWithExpr(
                      innerObject,
                      propertyContext.getMongoField(),
                      all.getLambdaVariable(),
                      nestedExpression)
                  : innerObject;
            };
      }
    }
    return null;
  }

  private Bson getBsonForUriResourceLambdaAll(
      Member member, UriResourceLambdaAll all, PropertyContext propertyContext) {
    return getBsonForUriResourceLambdaAll(member, all, propertyContext, false, false);
  }

  private Bson getBsonForUriResourceLambdaAny(
      Member member, UriResourceLambdaAny any, PropertyContext propertyContext) {
    return getBsonForUriResourceLambdaAny(member, any, propertyContext, false, false, null);
  }

  private Bson getBsonForUriResourceLambdaAny(
      Member member,
      UriResourceLambdaAny any,
      PropertyContext propertyContext,
      boolean rethrowExprRequireException,
      boolean expressionOperantRequiredExceptionThrown,
      String parentLambdaVariable) {
    // TODO Fix Resolving like it was done to ALL lambda (check isExprMode() before return results)
    boolean nestedExpression = expressionOperantRequiredExceptionThrown;
    boolean elementMatchOperantRequiredExceptionThrown = true;
    Supplier<Bson> function =
        () -> {
          if (any.getLambdaVariable() == null) {
            if (!this.context.isExprMode()) {
              throw new ExpressionOperantRequiredException("any() requires expression");
            }
            this.addUsedMongoDBProperty(propertyContext.getMongoFullPath());
            return prepareExprDocumentForAnyLambdaThatValidatesIfCollectionIsNotEmpty(
                propertyContext.getMongoField(), nestedExpression, parentLambdaVariable);
          }
          MongoFilterVisitor innerMongoFilterVisitor =
              new MongoFilterVisitor(
                  edmPropertyMongoPathResolver,
                  MongoFilterVisitorContext.builder()
                      .lambdaVariableAliases(
                          prepareMapOfLambadaVariableAliases(
                              any.getLambdaVariable(),
                              prepareMemberDocument(propertyContext.getMongoField(), member),
                              LambdaType.ANY,
                              null))
                      .elementMatchContext(
                          new ElementMatchContext(propertyContext.getMongoField(), false))
                      .isLambdaAnyContext(true)
                      .isExprMode(nestedExpression)
                      .build(),
                  this.mongoFilterVisitorCommonContext);
          Bson innerObject =
              innerMongoFilterVisitor.visitLambdaExpression(
                  "ANY", any.getLambdaVariable(), any.getExpression());
          this.addUsedMongoDBProperties(innerMongoFilterVisitor.getUsedMongoDBProperties());
          this.addUsedNavigationProperties(innerMongoFilterVisitor.getUsedNavigationProperties());
          return innerMongoFilterVisitor.context.isExprMode()
              ? innerMongoFilterVisitor.prepareExprDocumentForAnyLambdaWithExpr(
                  innerObject,
                  propertyContext.getMongoField(),
                  any.getLambdaVariable(),
                  nestedExpression,
                  parentLambdaVariable)
              : prepareDocumentForAnyLambda(innerObject, propertyContext.getMongoField(), member);
        };
    boolean multipleElementMatchOperantRequiredExceptionThrown = false;
    boolean allVariantTested = false;
    while (!allVariantTested) {
      try {
        allVariantTested =
            expressionOperantRequiredExceptionThrown
                && elementMatchOperantRequiredExceptionThrown
                && multipleElementMatchOperantRequiredExceptionThrown;
        return function.get();
      } catch (ExpressionOperantRequiredException ex) {
        if (rethrowExprRequireException) {
          throw new ExpressionOperantRequiredException(
              "ExpressionOperantRequiredException requires to rethrown for the ALL lambda", ex);
        }
        expressionOperantRequiredExceptionThrown = true;
        if (any.getLambdaVariable() == null) {
          this.addUsedMongoDBProperty(propertyContext.getMongoFullPath());
          return prepareExprDocumentForAnyLambdaThatValidatesIfCollectionIsNotEmpty(
              propertyContext.getMongoField(), nestedExpression, parentLambdaVariable);
        }
        function =
            () -> {
              MongoFilterVisitor innerMongoFilterVisitor =
                  new MongoFilterVisitor(
                      edmPropertyMongoPathResolver,
                      MongoFilterVisitorContext.builder()
                          .lambdaVariableAliases(
                              prepareMapOfLambadaVariableAliases(
                                  any.getLambdaVariable(),
                                  prepareMemberDocument(propertyContext.getMongoField(), member),
                                  LambdaType.ANY,
                                  null))
                          .isLambdaAnyContext(true)
                          .isExprMode(true)
                          .build(),
                      this.mongoFilterVisitorCommonContext);
              Bson innerObject =
                  innerMongoFilterVisitor.visitLambdaExpression(
                      "ANY", any.getLambdaVariable(), any.getExpression());
              this.addUsedMongoDBProperties(innerMongoFilterVisitor.getUsedMongoDBProperties());
              this.addUsedNavigationProperties(
                  innerMongoFilterVisitor.getUsedNavigationProperties());
              return innerMongoFilterVisitor.prepareExprDocumentForAnyLambdaWithExpr(
                  innerObject,
                  propertyContext.getMongoField(),
                  any.getLambdaVariable(),
                  nestedExpression,
                  parentLambdaVariable);
            };
      } catch (ElementMatchOperantRequiredException ex) {
        elementMatchOperantRequiredExceptionThrown = true;
        MongoFilterVisitor innerMongoFilterVisitor =
            new MongoFilterVisitor(
                edmPropertyMongoPathResolver,
                MongoFilterVisitorContext.builder()
                    .lambdaVariableAliases(
                        prepareMapOfLambadaVariableAliases(
                            any.getLambdaVariable(),
                            prepareMemberDocument(propertyContext.getMongoField(), member),
                            LambdaType.ANY,
                            new ElementMatchContext(propertyContext.getMongoField(), false)))
                    .isLambdaAnyContext(true)
                    .isExprMode(expressionOperantRequiredExceptionThrown)
                    .elementMatchContext(
                        new ElementMatchContext(propertyContext.getMongoField(), false))
                    .build(),
                this.mongoFilterVisitorCommonContext);
        function =
            () -> {
              Bson innerObject =
                  innerMongoFilterVisitor.visitLambdaExpression(
                      "ANY", any.getLambdaVariable(), any.getExpression());
              this.addUsedMongoDBProperties(innerMongoFilterVisitor.getUsedMongoDBProperties());
              this.addUsedNavigationProperties(
                  innerMongoFilterVisitor.getUsedNavigationProperties());
              return innerMongoFilterVisitor.context.isExprMode()
                  ? innerMongoFilterVisitor.prepareExprDocumentForAnyLambdaWithExpr(
                      innerObject,
                      propertyContext.getMongoField(),
                      any.getLambdaVariable(),
                      nestedExpression,
                      parentLambdaVariable)
                  : innerMongoFilterVisitor.prepareElementMatchDocumentForAnyLambda(
                      innerObject, propertyContext.getMongoField());
            };
      } catch (MultipleElementMatchOperantRequiredException ex) {
        multipleElementMatchOperantRequiredExceptionThrown = true;
        MongoFilterVisitor innerMongoFilterVisitor =
            new MongoFilterVisitor(
                edmPropertyMongoPathResolver,
                MongoFilterVisitorContext.builder()
                    .lambdaVariableAliases(
                        prepareMapOfLambadaVariableAliases(
                            any.getLambdaVariable(),
                            prepareMemberDocument(propertyContext.getMongoField(), member),
                            LambdaType.ANY,
                            new ElementMatchContext(propertyContext.getMongoField(), true)))
                    .isLambdaAnyContext(true)
                    .isExprMode(expressionOperantRequiredExceptionThrown)
                    .elementMatchContext(
                        new ElementMatchContext(propertyContext.getMongoField(), true))
                    .build(),
                this.mongoFilterVisitorCommonContext);
        function =
            () -> {
              Bson innerObject =
                  innerMongoFilterVisitor.visitLambdaExpression(
                      "ANY", any.getLambdaVariable(), any.getExpression());
              this.addUsedMongoDBProperties(innerMongoFilterVisitor.getUsedMongoDBProperties());
              this.addUsedNavigationProperties(
                  innerMongoFilterVisitor.getUsedNavigationProperties());
              return innerObject;
            };
      }
    }
    return null;
  }

  private Bson prepareExprDocumentForAnyLambdaWithExpr(
      Bson innerPartWrapper,
      String field,
      String lambdaVariable,
      boolean nestedExpr,
      String parentLambdaVariable) {
    Bson innerPart = unwrapWrapperIfNeeded(innerPartWrapper);
    String fieldReference = "$" + field;
    if (nestedExpr && parentLambdaVariable != null) {
      fieldReference = "$$" + parentLambdaVariable + "." + field;
    }
    Document innerDocument =
        new Document(
            "$gt",
            Arrays.asList(
                new Document(
                    "$size",
                    new Document(
                        "$filter",
                        new Document(
                                "input",
                                new Document("$ifNull", Arrays.asList(fieldReference, List.of())))
                            .append("as", lambdaVariable)
                            .append("cond", innerPart))),
                0));
    return nestedExpr ? innerDocument : new Document("$expr", innerDocument);
  }

  private Bson prepareDocumentForAnyLambda(Bson innerPartBson, String field, Member member) {
    Bson innerPart = unwrapWrapperIfNeeded(innerPartBson);
    if (isBsonWrapper(innerPartBson)) {
      BsonWrapperProperties bsonWrapperProperties = extractBsonWrapperProperties(innerPartBson);
      if (bsonWrapperProperties.getMethodKind() != null
          || bsonWrapperProperties.getBinaryOperator() != null) {
        return prepareElementMatchDocumentForAnyLambda(innerPart, field);
      }
      //     if (BinaryOperatorKind.AND.equals(bsonWrapperProperties.getBinaryOperator())) {
      //       return prepareElementMatchDocumentForAnyLambda(innerPart, field);
      //     }
    }
    return prepareElementMatchDocumentForAnyLambda(innerPart, field);
  }

  private Bson prepareExprDocumentForAnyLambdaThatValidatesIfCollectionIsNotEmpty(
      String field, boolean nestedExpr, String parentLambdaVariable) {
    String fieldReference = "$" + field;
    if (nestedExpr && parentLambdaVariable != null) {
      fieldReference = "$$" + parentLambdaVariable + "." + field;
    }
    Document innerDocument =
        new Document(
            "$gt",
            Arrays.asList(
                new Document(
                    "$size", new Document("$ifNull", Arrays.asList(fieldReference, List.of()))),
                0));
    return nestedExpr ? innerDocument : new Document("$expr", innerDocument);
  }

  private Bson prepareExprDocumentForAllLambdaWithExpr(
      Bson innerPart, String field, String lambdaVariable) {
    return prepareExprDocumentForAllLambdaWithExpr(innerPart, field, lambdaVariable, false);
  }

  private Bson prepareExprDocumentForAllLambdaWithExpr(
      Bson innerPart, String field, String lambdaVariable, boolean nestedExpr) {
    String fieldReference = "$" + field;
    if (nestedExpr && this.context.parentLambdaVariable() != null) {
      // TODO Add lambdas branch with correct order
      fieldReference = "$$" + this.context.parentLambdaVariable() + "." + field;
    }
    Document innerDocument =
        new Document(
            "$eq",
            Arrays.asList(
                new Document(
                    "$size",
                    new Document(
                        "$filter",
                        new Document(
                                "input",
                                new Document("$ifNull", Arrays.asList(fieldReference, List.of())))
                            .append("as", lambdaVariable)
                            .append("cond", innerPart))),
                /*
                 * The all operator applies a Boolean expression to each member of a collection and returns true if the expression is true for all members of the collection, otherwise it returns false.
                 * This implies that the all operator always returns true for an empty collection.
                 * https://docs.oasis-open.org/odata/odata/v4.01/os/part2-url-conventions/odata-v4.01-os-part2-url-conventions.html
                 */
                new Document(
                    "$size", new Document("$ifNull", Arrays.asList(fieldReference, List.of())))
                //                new Document(
                //                    "$cond",
                //                    Arrays.asList(
                //                        new Document(
                //                            "$eq", Arrays.asList(new Document("$type", "$" +
                // field), "array")),
                //                        new Document("$size", fieldReference),
                //                        -1))

                ));
    return nestedExpr ? innerDocument : new Document("$expr", innerDocument);
  }

  private Bson prepareElementMatchDocumentForAnyLambda(Bson innerPart, String field) {
    return new Document(field, new Document("$elemMatch", innerPart));
  }

  private Bson prepareElementMatchDocumentForAllLambda(
      Bson innerPart, String field, boolean returnUnwrappedBson) {
    if (this.context.isElementMatchContext()) {
      if (innerPart
          .toBsonDocument()
          .containsKey(this.context.getElementMatchContext().getProperty())) {
        BsonValue innerValuePart =
            innerPart.toBsonDocument().get(this.context.getElementMatchContext().getProperty());
        if (!innerValuePart.isDocument() && !innerValuePart.isRegularExpression()) {
          if (returnUnwrappedBson) {
            return new Document("$eq", innerValuePart);
          }
          return new Document(
              field,
              new Document(
                  "$not", new Document("$elemMatch", new Document("$ne", innerValuePart))));
        }
        if (returnUnwrappedBson) {
          return innerValuePart.asDocument();
        }
        return new Document(
            field,
            new Document("$not", new Document("$elemMatch", new Document("$not", innerValuePart))));
      } else {
        BsonDocument doc = innerPart.toBsonDocument();
        if (doc.size() == 1 && !doc.getFirstKey().startsWith("$")) {
          String innerField = doc.getFirstKey();
          BsonValue innerValuePart = doc.get(innerField);
          Bson finalValue = null;
          if (!innerValuePart.isDocument() && !innerValuePart.isRegularExpression()) {
            finalValue = new Document("$eq", innerValuePart);
          }
          return new Document(
              field,
              new Document(
                  "$not",
                  new Document(
                      "$elemMatch",
                      new Document(
                          innerField,
                          new Document(
                              "$not", finalValue == null ? innerValuePart : finalValue)))));
        }
      }
      if (returnUnwrappedBson) {
        return innerPart.toBsonDocument();
      }
    }
    return new Document(
        field, new Document("$not", new Document("$elemMatch", new Document("$not", innerPart))));
  }

  private List<Bson> tryExtractElementMatchDocumentForAnyLambda(Bson innerPart, String field) {
    if (innerPart.toBsonDocument().containsKey("$or")) {
      return (List<Bson>) innerPart.toBsonDocument().get("$or");
    }
    return List.of(prepareElementMatchDocumentForAnyLambda(innerPart, field));
  }

  private List<Bson> tryExtractElementMatchDocumentForAllLambdaWithAndOperator(
      Bson innerPart, String field) {
    if (innerPart.toBsonDocument().containsKey("$and")) {
      return (List<Bson>) innerPart.toBsonDocument().get("$and");
    }
    return List.of(prepareElementMatchDocumentForAllLambda(innerPart, field, false));
  }

  private List<Bson> tryExtractElementMatchDocumentForAllLambdaWithOrOperator(
      Bson innerPart, String field) {
    if (innerPart.toBsonDocument().containsKey("$or")) {
      return (List<Bson>) innerPart.toBsonDocument().get("$or");
    }
    return List.of(prepareElementMatchDocumentForAllLambda(innerPart, field, true));
  }

  private String resolvePropertyTypeBasedOnMember(Member member) {
    List<UriResource> parts = member.getResourcePath().getUriResourceParts();
    for (int i = parts.size() - 1; i >= 0; i--) {
      UriResource part = parts.get(i);
      if (part instanceof UriResourceProperty) {
        EdmType type = ((UriResourceProperty) part).getType();
        return type != null && type.getFullQualifiedName() != null
            ? type.getFullQualifiedName().toString()
            : null;
      } else if (part instanceof UriResourceNavigation) {
        EdmType type = ((UriResourceNavigation) part).getType();
        return type != null && type.getFullQualifiedName() != null
            ? type.getFullQualifiedName().toString()
            : null;
      }
    }
    return null;
  }

  private Document prepareMemberDocument(String field, Member member) {
    PropertyContext propertyContext = prepareProperty(field, member);
    Document result =
        new Document(ODATA_MEMBER_PROPERTY, field)
            .append(ODATA_MEMBER_EDM_PROPERTY, propertyContext.getEdmField());
    String propertyType = resolvePropertyTypeBasedOnMember(member);
    if (propertyType != null) {
      result.append(ODATA_MEMBER_TYPE_PROPERTY, resolvePropertyTypeBasedOnMember(member));
    }
    if (edmPropertyMongoPathResolver != null) {
      MongoPathResolution mongoPathResolution =
          edmPropertyMongoPathResolver.resolveMongoPathForEDMPath(
              context.resolveFullEdmPathForMember(member));
      if (mongoPathResolution.getType() != null && !mongoPathResolution.getType().isBlank()) {
        result.append(ODATA_MEMBER_TYPE_PROPERTY, mongoPathResolution.getType());
      }
      result.append(ODATA_MEMBER_MONGO_FIELD_FULL_PATH, mongoPathResolution.getMongoPath());
      if (member.getResourcePath().getUriResourceParts().get(0)
          instanceof UriResourceLambdaVariable) {
        UriResourceLambdaVariable variable =
            (UriResourceLambdaVariable) member.getResourcePath().getUriResourceParts().get(0);
        String lambdaPath =
            this.context
                .resolveFullPathForLambdaVariable(variable.getVariableName())
                .replace(".", "/");
        MongoPathResolution lambdaMongoPath =
            edmPropertyMongoPathResolver.resolveMongoPathForEDMPath(lambdaPath);
        result.append(
            ODATA_MEMBER_MONGO_FIELD_REFERENCE,
            mongoPathResolution
                .getMongoPath()
                .substring(lambdaMongoPath.getMongoPath().length() + 1));
      } else {
        result.append(ODATA_MEMBER_MONGO_FIELD_REFERENCE, mongoPathResolution.getMongoPath());
      }
      //      finalPropertyName = mongoPathResolution.getMongoPath();
      // TODO mongo property
      // TODO mongo full path
      // TODO
      // if no lambda variable then take the whole path
      // if any lambda variable then (memberFullPath - lambdaPath) set as finalPath
    }
    return result;
  }

  private Document enrichDocumentWithMongoProperties(
      Document document, String field, Member member) {
    PropertyContext propertyContext = prepareProperty(field, member);
    if (propertyContext.getMongoField() != null) {
      document.append(ODATA_MEMBER_MONGO_FIELD_REFERENCE, propertyContext.getMongoField());
      document.append(ODATA_MEMBER_MONGO_FIELD_FULL_PATH, propertyContext.getMongoFullPath());
    }
    return document;
  }

  private PropertyContext prepareProperty(String field, Member member) {
    String mongoField = null;
    String mongoFullPath = null;
    if (member != null && member.getResourcePath() != null) {
      addUsedNavigationProperties(
          NavigationPropertyExtractor.extract(
              member.getResourcePath().getUriResourceParts(),
              null,
              edmPropertyMongoPathResolver,
              this.context::resolveFullPathForLambdaVariable));
    }
    if (edmPropertyMongoPathResolver != null) {
      MongoPathResolution mongoPathResolution =
          edmPropertyMongoPathResolver.resolveMongoPathForEDMPath(
              context.resolveFullEdmPathForMember(member));
      mongoField = mongoPathResolution.getMongoPath();
      mongoFullPath = mongoPathResolution.getMongoPath();
      if (member.getResourcePath().getUriResourceParts().get(0) instanceof UriResourceLambdaVariable
          && member.getResourcePath().getUriResourceParts().size() > 1) {
        UriResourceLambdaVariable variable =
            (UriResourceLambdaVariable) member.getResourcePath().getUriResourceParts().get(0);
        String lambdaPath =
            this.context
                .resolveFullPathForLambdaVariable(variable.getVariableName())
                .replace(".", "/");
        MongoPathResolution lambdaMongoPath =
            edmPropertyMongoPathResolver.resolveMongoPathForEDMPath(lambdaPath);
        mongoField =
            mongoPathResolution
                .getMongoPath()
                .substring(lambdaMongoPath.getMongoPath().length() + 1);
      }
    }
    return new PropertyContext(extractFieldName(member), mongoField, mongoFullPath);
  }

  private static final class PropertyContext {
    private final String edmField;
    private final String mongoField;
    private final String mongoFullPath;

    /** getEdmField method. */
    public String getEdmField() {
      return edmField;
    }

    /** getMongoField method. */
    public String getMongoField() {
      return mongoField;
    }

    /** getMongoFullPath method. */
    public String getMongoFullPath() {
      return mongoFullPath;
    }

    /** PropertyContext constructor. */
    public PropertyContext(String edmField, String mongoField, String mongoFullPath) {
      this.edmField = edmField;
      this.mongoField = mongoField;
      this.mongoFullPath = mongoFullPath;
    }
  }

  private Document prepareMemberDocument(String field, EdmType edmType) {
    Document result = new Document(ODATA_MEMBER_PROPERTY, field);
    result.append(ODATA_MEMBER_TYPE_PROPERTY, edmType.getFullQualifiedName().toString());
    return result;
  }

  private Document prepareWrappedMemberDocumentForLambda(Bson bson) {
    Document result = new Document(bson.toBsonDocument());
    result.append(ODATA_MEMBER_IS_LAMBDA_PROPERTY, true);
    return result;
  }

  private Document prepareMemberDocumentForLambda(
      PropertyContext propertyContext, EdmType edmType, String lambdaRootProperty) {
    Document result = prepareMemberDocument(propertyContext.getMongoField(), edmType);
    result.append(ODATA_MEMBER_LAMBDA_ROOT_PROPERTY, lambdaRootProperty);
    result.append(ODATA_MEMBER_MONGO_FIELD_REFERENCE, propertyContext.getMongoField());
    result.append(ODATA_MEMBER_MONGO_FIELD_FULL_PATH, propertyContext.getMongoFullPath());
    result.append(ODATA_MEMBER_EDM_PROPERTY, propertyContext.getEdmField());
    return result;
  }

  // --- Binary operators ---
  @Override
  public Bson visitBinaryOperator(BinaryOperatorKind operator, Bson leftWrapper, Bson rightWrapper)
      throws ExpressionVisitException, ODataApplicationException {
    Bson left = unwrapWrapperIfNeeded(leftWrapper);
    Bson right = unwrapWrapperIfNeeded(rightWrapper);
    Supplier<Bson> mainSupplier =
        () -> {
          switch (operator) {
            case EQ:
              return combineEq(left, right);
            case NE:
              return combineFieldOp(left, right, Filters::ne);
            case GT:
              return combineFieldOp(left, right, Filters::gt);
            case GE:
              return combineFieldOp(left, right, Filters::gte);
            case LT:
              return combineFieldOp(left, right, Filters::lt);
            case LE:
              return combineFieldOp(left, right, Filters::lte);
            case ADD:
              return combineArithmeticOp(left, right, "$add");
            case SUB:
              return combineArithmeticOp(left, right, "$subtract");
            case MUL:
              return combineArithmeticOp(left, right, "$multiply");
            case DIV:
              return combineArithmeticOp(left, right, "$divide");
            case MOD:
              return combineArithmeticOp(left, right, "$mod");
            case AND:
              if ((this.context.isLambdaAnyContext() || this.context.isLambdaAllContext())
                  && !this.context.isExprMode()
                  && !this.context.isElementMatchContext()) {
                throw new ElementMatchOperantRequiredException(
                    "Required elementMatch for operator [%s], left [%s], right [%s]"
                        .formatted(operator, left, right));
              }
              if (this.context.isElementMatchContext()) {
                if (this.context.isLambdaAllContext()
                    && !this.context.getElementMatchContext().isMultipleElemMatch()
                    && !this.context.isExprMode()) {
                  throw new MultipleElementMatchOperantRequiredException(
                      "Multiple elemMatch required");
                }

                if (this.context.isLambdaAllContext()
                    && this.context.getElementMatchContext().isMultipleElemMatch()) {
                  BsonDocument leftDoc = left.toBsonDocument();
                  BsonDocument rightDoc = right.toBsonDocument();
                  Document leftPartDocument = new Document();
                  Document partPartDocument = new Document();
                  enrichDocumentWithQueryDocumentValues(leftDoc, leftPartDocument);
                  enrichDocumentWithQueryDocumentValues(rightDoc, partPartDocument);
                  List<Bson> andFilters =
                      Stream.concat(
                              tryExtractElementMatchDocumentForAllLambdaWithAndOperator(
                                  leftPartDocument,
                                  this.context.getElementMatchContext().getProperty())
                                  .stream(),
                              tryExtractElementMatchDocumentForAllLambdaWithAndOperator(
                                  partPartDocument,
                                  this.context.getElementMatchContext().getProperty())
                                  .stream())
                          .toList();
                  return new Document("$and", andFilters);
                }
                BsonDocument leftDoc = left.toBsonDocument();
                BsonDocument rightDoc = right.toBsonDocument();
                Document leftPartDocument = new Document();
                Document rightPartDocument = new Document();
                enrichDocumentWithQueryDocumentValues(leftDoc, leftPartDocument);
                enrichDocumentWithQueryDocumentValues(rightDoc, rightPartDocument);
                // Checking keys conflict
                if (leftPartDocument.keySet().stream().anyMatch(rightPartDocument::containsKey)) {
                  //                  if (this.context.isLambdaAnyContext() &&
                  // !this.context.isExprMode() &&
                  //                          !this.context.isNestedLambdaAllContext() &&
                  // !this.context.getElementMatchContext().isMultipleElemMatch()) {
                  //                    throw new MultipleElementMatchOperantRequiredException(
                  //                            "Multiple elemMatch required for ANY lambda");
                  //                  }
                  throw new ExpressionOperantRequiredException("Operators duplicated!");
                }
                Document finalDOcument = new Document();
                finalDOcument.putAll(leftPartDocument);
                finalDOcument.putAll(rightPartDocument);
                return finalDOcument;
              }
              return Filters.and(left, right);
            case OR:
              if ((this.context.isLambdaAnyContext() || this.context.isLambdaAllContext())
                  && !this.context.isExprMode()
                  && !this.context.isElementMatchContext()) {
                throw new ElementMatchOperantRequiredException(
                    "Required elementMatch for operator [%s], left [%s], right [%s]"
                        .formatted(operator, left, right));
              }
              if (this.context.isElementMatchContext()) {
                if (!this.context.getElementMatchContext().isMultipleElemMatch()) {
                  throw new MultipleElementMatchOperantRequiredException(
                      "Multiple elemMatch required");
                }
                if (this.context.isLambdaAnyContext()) {
                  List<Bson> orFilters =
                      Stream.concat(
                              tryExtractElementMatchDocumentForAnyLambda(
                                  left, this.context.getElementMatchContext().getProperty())
                                  .stream(),
                              tryExtractElementMatchDocumentForAnyLambda(
                                  right, this.context.getElementMatchContext().getProperty())
                                  .stream())
                          .toList();
                  return new Document("$or", orFilters);
                } else if (this.context.isLambdaAllContext()) {
                  // TODO FIX ALL
                  if (!this.context.isExprMode()) {
                    throw new ExpressionOperantRequiredException(
                        "ALL lambda for OR operator required expr");
                  }
                  List<Bson> orFilters =
                      Stream.concat(
                              tryExtractElementMatchDocumentForAllLambdaWithOrOperator(
                                  left, this.context.getElementMatchContext().getProperty())
                                  .stream(),
                              tryExtractElementMatchDocumentForAllLambdaWithOrOperator(
                                  right, this.context.getElementMatchContext().getProperty())
                                  .stream())
                          .toList();
                  // TODO validate if expression required
                  //            Document main = new Document();
                  //            main.putAll(orFilters.get(0).toBsonDocument());
                  //            main.putAll(orFilters.get(1).toBsonDocument());
                  //            return new Document(
                  //                this.context.getElementMatchContext().getProperty(),
                  //                new Document("$not", new Document("$elemMatch", new
                  // Document("$not",
                  // main))));
                  return new Document("$or", orFilters);
                }
              }
              return Filters.or(left, right);
            default:
              throw new UnsupportedOperationException("Operator not supported: " + operator);
          }
        };
    if (this.context.isRootContext()) {
      try {
        return bsonWrapper(
            mainSupplier.get(),
            BsonWrapperProperties.builder().withBinaryOperator(operator).build());
      } catch (ExpressionOperantRequiredException ex) {
        MongoFilterVisitor innerVisitor =
            new MongoFilterVisitor(
                edmPropertyMongoPathResolver,
                MongoFilterVisitorContext.builder().isExprMode(true).build(),
                this.mongoFilterVisitorCommonContext);
        Bson exprBson =
            unwrapWrapperIfNeeded(innerVisitor.visitBinaryOperator(operator, left, right));
        this.addUsedMongoDBProperties(innerVisitor.getUsedMongoDBProperties());
        this.addUsedNavigationProperties(innerVisitor.getUsedNavigationProperties());
        return new Document("$expr", exprBson);
      }
    }
    return bsonWrapper(
        mainSupplier.get(), BsonWrapperProperties.builder().withBinaryOperator(operator).build());
  }

  private void enrichDocumentWithQueryDocumentValues(BsonDocument doc, Document finalDOcument) {
    if (doc.containsKey(this.context.getElementMatchContext().getProperty())) {
      BsonValue value = doc.get(this.context.getElementMatchContext().getProperty());
      if (value.isDocument()) {
        finalDOcument.putAll(value.asDocument());
      } else {
        finalDOcument.append("$eq", value);
      }
    } else {
      finalDOcument.putAll(doc);
    }
  }

  // --- Unary operators ---
  @Override
  public Bson visitUnaryOperator(UnaryOperatorKind operator, Bson operand) {
    if (operator == UnaryOperatorKind.NOT) {
      return Filters.not(operand);
    }
    throw new UnsupportedOperationException("Unary operator not supported: " + operator);
  }

  // --- Methods (functions) ---
  @Override
  public Bson visitMethodCall(MethodKind methodCall, List<Bson> wrappedParameters)
      throws ExpressionVisitException {
    Bson result;
    List<Bson> parameters =
        wrappedParameters == null
            ? null
            : wrappedParameters.stream()
                .map(MongoFilterVisitor::unwrapWrapperIfNeeded)
                .collect(Collectors.toList());
    switch (parameters.size()) {
      case 1:
        result = visitMethodWithOneParameter(methodCall, parameters);
        break;
      case 2:
        result = visitMethodWithTwoParameters(methodCall, parameters);
        break;
      default:
        throw new UnsupportedOperationException("Method not supported: " + methodCall);
    }
    return bsonWrapper(result, BsonWrapperProperties.builder().withMethodKind(methodCall).build());
  }

  private Bson visitMethodWithTwoParameters(MethodKind methodCall, List<Bson> parameters) {
    String field = resolveMongoField(parameters.get(0));
    String value = extractValue(parameters.get(1));
    String pattern = null;
    if (value == null || field == null) {
      if (!this.context.isExprMode()) {
        throw new ExpressionOperantRequiredException("value for regex pattern is null");
      }
    }
    switch (methodCall) {
      case STARTSWITH:
        if (value == null) {
          return new Document(
              "$eq",
              Arrays.asList(
                  new Document(
                      "$indexOfBytes",
                      Arrays.asList(
                          field == null ? parameters.get(0) : "$" + field, parameters.get(1))),
                  0));
        } else {
          pattern = "^" + Pattern.quote(value);
        }
        break;
      case ENDSWITH:
        if (value == null) {
          new Document(
              "$endsWith",
              new Document("input", field == null ? parameters.get(0) : "$" + field)
                  .append("suffix", parameters.get(1)));
          return new Document(
              "$eq",
              Arrays.asList(
                  new Document(
                      "$substrBytes",
                      Arrays.asList(
                          field == null ? parameters.get(0) : "$" + field,
                          new Document(
                              "$subtract",
                              Arrays.asList(
                                  new Document(
                                      "$strLenBytes",
                                      field == null ? parameters.get(0) : "$" + field),
                                  new Document("$strLenBytes", parameters.get(1)))),
                          new Document("$strLenBytes", parameters.get(1)))),
                  parameters.get(1)));
        } else {
          pattern = Pattern.quote(value) + "$";
        }
        break;
      case CONTAINS:
        if (value == null) {
          return new Document(
              "$gte",
              Arrays.asList(
                  new Document(
                      "$indexOfBytes",
                      Arrays.asList(
                          field == null ? parameters.get(0) : "$" + field, parameters.get(1))),
                  0));
        } else {
          pattern = Pattern.quote(value);
        }
        break;
      default:
        throw new UnsupportedOperationException("Method not supported: " + methodCall);
    }
    if (!this.context.isExprMode()
        && this.context.isLambdaAnyContext()
        && !this.context.isElementMatchContext()
        && !this.context.isNestedLambdaAllContext()) {
      field = this.context.enrichFieldPathWithRootPathIfNecessary(field);
    }
    return this.context.isExprMode()
        ? prepareRegexMatchExpr(
            field == null ? parameters.get(0) : field, Pattern.compile(pattern).pattern())
        : this.context.isElementMatchContext()
            ? prepareRegexOperator(field, Pattern.compile(pattern).pattern())
            : Filters.regex(field, Pattern.compile(pattern));
  }

  private Bson prepareRegexOperator(String field, String regex) {
    Document regexObject = new Document("$regex", regex);
    if (field != null
        && !field.startsWith("$")
        && this.context.isElementMatchContext()
        && !field.equals(this.context.getElementMatchContext().getProperty())) {
      return new Document(field, regexObject);
    }
    return regexObject;
  }

  private Bson prepareRegexMatchExpr(Object input, String regex) {
    return new Document("$regexMatch", new Document("input", input).append("regex", regex));
  }

  private Bson visitMethodWithOneParameter(MethodKind methodCall, List<Bson> parameters) {
    String field = resolveMongoField(parameters.get(0));
    Object value = extractValueObj(parameters.get(0));
    String type = extractFieldType(parameters.get(0));
    value = tryConvertValueByEdmType(value, type);
    Object passedValue = null;
    if (field != null) {
      passedValue = this.context.isExprMode() ? field : "$" + field;
    } else if (value != null) {
      passedValue = value;
    }
    ODataMongoFunctionMapper.MappedFunction mongoOperator =
        ODataMongoFunctionMapper.toOneArgumentMongoOperator(methodCall.toString());
    if (mongoOperator != null) {
      if ((this.context.isLambdaAnyContext() || this.context.isLambdaAllContext())
          && !mongoOperator.isResultBoolean()) {
        if (!this.context.isExprMode()) {
          throw new ExpressionOperantRequiredException(
              "Operant [%s] mapped from [%s] requires expr"
                  .formatted(mongoOperator.getMappedFunction(), methodCall.toString()));
        }
      }
      return new Document(mongoOperator.getMappedFunction(), passedValue);
    } else {

      switch (methodCall) {
        case TRIM:
          return new Document("$trim", new Document("input", value));
      }
      throw new UnsupportedOperationException("Method not supported: " + methodCall);
    }
  }

  // --- Helpers ---
  /**
   * Resolves the operand for an arithmetic operation. If the operand is a field reference, it
   * prepends '$' for MongoDB expression syntax. If it is a literal, it extracts and converts the
   * value. As a fallback, if it cannot be resolved as a field or literal, the raw Bson operand is
   * returned. This fallback behavior successfully facilitates nested arithmetic operations (e.g.,
   * (A + B) * C) by passing the nested Bson document directly into the operator array.
   *
   * @param operand the Bson operand to resolve
   * @return the resolved operand (String for field, Object for literal, or original Bson for nested
   *     expressions)
   */
  private Object resolveOperandForArithmetic(Bson operand) {
    String field = resolveMongoField(operand);
    if (field != null) {
      return field.startsWith("$") ? field : "$" + field;
    }
    Object value = extractValueObj(operand);
    if (value != null) {
      String type = extractFieldType(operand);
      Object converted = tryConvertValueByEdmType(value, type);
      return converted != null ? converted : value;
    }
    return operand;
  }

  /**
   * Combines left and right operands into a MongoDB arithmetic operator document. This method
   * enforces strict $expr mode because MongoDB arithmetic operators ($add, $subtract, $multiply,
   * $divide, $mod) are only valid inside $expr contexts or aggregation pipelines.
   *
   * @param left the left operand
   * @param right the right operand
   * @param mongoOperator the MongoDB arithmetic operator (e.g., "$add")
   * @return the combined Bson document
   */
  private Bson combineArithmeticOp(Bson left, Bson right, String mongoOperator) {
    if (!this.context.isExprMode()) {
      throw new ExpressionOperantRequiredException("Arithmetic operators require expression mode");
    }
    Object leftOperand = resolveOperandForArithmetic(left);
    Object rightOperand = resolveOperandForArithmetic(right);
    return new Document(mongoOperator, Arrays.asList(leftOperand, rightOperand));
  }

  private Bson combineEq(Bson left, Bson right) {
    String field = extractField(left);
    String rightField = extractField(right);
    Object value = extractValueObj(right);
    String type = extractFieldType(left);
    value = tryConvertValueByEdmType(value, type);
    Object rightOperant = value == null ? (rightField == null ? right : rightField) : value;
    if (field == null) {
      return this.context.isExprMode()
          ? new Document("$eq", Arrays.asList(left, rightOperant))
          : new Document("$expr", new Document("$eq", Arrays.asList(left, rightOperant)));
    }
    if (this.context.isExprMode()) {
      return new Document("$eq", Arrays.asList(field, rightOperant));
    }
    if (this.context.isLambdaAnyContext()
        && isLambdaMemberReference(left)
        && this.context.isElementMatchContext()) {
      return new Document("$eq", rightOperant);
    }
    if (this.context.isLambdaAnyContext()
        && !this.context.isElementMatchContext()
        && !this.context.isNestedLambdaAllContext()) {
      // TODO
      field = this.context.enrichFieldPathWithRootPathIfNecessary(field);
    }
    field = resolveMongoField(left);
    return Filters.eq(field, value);
  }

  private String resolveMongoField(Bson bson) {
    String field = extractField(bson);
    String mongoReference = extractMongoReference(bson);
    String mongoFullPath = extractMongoFullPath(bson);
    return mongoReference == null ? mongoFullPath == null ? field : mongoFullPath : mongoReference;
  }

  private Bson combineFieldOp(
      Bson left, Bson right, java.util.function.BiFunction<String, Object, Bson> fn) {
    String field = extractField(left);
    Object value = extractValueObj(right);
    String type = extractFieldType(left);
    value = tryConvertValueByEdmType(value, type);
    String mongoReference = extractMongoReference(left);
    String mongoFullPath = extractMongoFullPath(left);
    field = mongoReference == null ? mongoFullPath == null ? field : mongoFullPath : mongoReference;
    if (!this.context.isExprMode() && field == null) {
      throw new ExpressionOperantRequiredException(
          "The field is null for combineFieldOp, expression support is required");
    }
    if (this.context.isExprMode()) {
      String operatorKey = field == null ? "combineFieldOpOperatorKey" : field;
      Bson operatorObject = fn.apply(operatorKey, value);
      BsonDocument document = operatorObject.toBsonDocument();
      if (document.size() == 1 && document.containsKey(operatorKey)) {
        BsonValue operator = document.get(operatorKey);
        if (operator.isDocument()) {
          document = operator.asDocument();
          return new Document(
              document.getFirstKey(),
              Arrays.asList(field == null ? left : field, value == null ? right : value));
        }
      }
    }
    if (this.context.isLambdaAnyContext()
        && !this.context.isElementMatchContext()
        && !this.context.isNestedLambdaAllContext()) {
      field = this.context.enrichFieldPathWithRootPathIfNecessary(field);
    }
    Bson result = fn.apply(field, value);
    if (this.context.isLambdaAllContext()
        || (this.context.isLambdaAnyContext()
            && isLambdaMemberReference(left)
            && this.context.isElementMatchContext())) {
      if (!this.context.isElementMatchContext()) {
        throw new ElementMatchOperantRequiredException(
            "Required element match for the ALL lambda, left [%s], right [%s]"
                .formatted(left, right));
      }
      BsonDocument document = result.toBsonDocument();
      if (document.size() == 1 && document.containsKey(field)) {
        BsonValue operator = document.get(field);
        if (operator.isDocument()) {
          document = operator.asDocument();
          if (left.toBsonDocument().containsKey(ODATA_MEMBER_LAMBDA_ROOT_PROPERTY)
              && left.toBsonDocument().containsKey(ODATA_MEMBER_PROPERTY)) {
            return new Document(field, new Document(document.getFirstKey(), value));
          }
          return new Document(document.getFirstKey(), value);
        }
      }
    }
    return result;
  }

  private static String extractField(Bson bson) {
    BsonDocument document = bson.toBsonDocument();
    return document.containsKey(ODATA_MEMBER_PROPERTY)
        ? document.get(ODATA_MEMBER_PROPERTY).asString().getValue()
        : null;
  }

  private static String extractMongoReference(Bson bson) {
    BsonDocument document = bson.toBsonDocument();
    return document.containsKey(ODATA_MEMBER_MONGO_FIELD_REFERENCE)
        ? document.get(ODATA_MEMBER_MONGO_FIELD_REFERENCE).asString().getValue()
        : null;
  }

  private static String extractMongoFullPath(Bson bson) {
    BsonDocument document = bson.toBsonDocument();
    return document.containsKey(ODATA_MEMBER_MONGO_FIELD_FULL_PATH)
        ? document.get(ODATA_MEMBER_MONGO_FIELD_FULL_PATH).asString().getValue()
        : null;
  }

  private String extractValue(Bson bson) {
    BsonDocument document = bson.toBsonDocument();
    return document.containsKey(CUSTOM_LITERAL_VALUE_PROPERTY)
        ? document.get(CUSTOM_LITERAL_VALUE_PROPERTY).asString().getValue()
        : null;
  }

  private Object extractValueObj(Bson bson) {
    return bson.toBsonDocument().get(CUSTOM_LITERAL_VALUE_PROPERTY);
  }

  private String extractFieldType(Bson field) {
    BsonDocument document = field.toBsonDocument();
    return document.containsKey(ODATA_MEMBER_TYPE_PROPERTY)
        ? document.get(ODATA_MEMBER_TYPE_PROPERTY).asString().getValue()
        : null;
  }

  private Object tryConvertValueByEdmType(Object value, String type) {
    return this.mongoFilterVisitorCommonContext.oDataToBsonConverter().toBsonValue(value, type);
  }

  // --- Not used in this example ---
  @Override
  public Bson visitAlias(String aliasName) {
    throw new UnsupportedOperationException();
  }

  @Override
  /** visitTypeLiteral method. */
  public Bson visitTypeLiteral(EdmType edmType)
      throws ExpressionVisitException, ODataApplicationException {
    return null;
  }

  @Override
  public Bson visitLambdaExpression(
      String lambdaFunction, String lambdaVariable, Expression expression) {
    try {
      // Visit the inner expression
      Bson inner = expression.accept(this);
      return inner;

    } catch (ExpressionVisitException | ODataApplicationException e) {
      throw new RuntimeException(e);
    }
  }

  @Override
  /** visitLambdaReference method. */
  public Bson visitLambdaReference(String s) {
    throw new UnsupportedOperationException();
  }

  @Override
  /** visitEnum method. */
  public Bson visitEnum(EdmEnumType edmEnumType, List<String> list)
      throws ExpressionVisitException, ODataApplicationException {
    return null;
  }

  @Override
  /** visitBinaryOperator method. */
  public Bson visitBinaryOperator(BinaryOperatorKind operator, Bson left, List<Bson> list)
      throws ExpressionVisitException, ODataApplicationException {
    switch (operator) {
      case IN:
        String field = resolveMongoField(left);
        String type = extractFieldType(left);
        List<Object> values =
            list.stream()
                .map(this::extractValueObj)
                .map(v -> tryConvertValueByEdmType(v, type))
                .toList();
        if (this.context.isExprMode()) {
          return new Document("$in", Arrays.asList(field, values));
        }
        if (isLambdaMemberReference(left) && this.context.isElementMatchContext()) {
          return new Document("$in", values);
        }
        return Filters.in(field, values);
      default:
        throw new UnsupportedOperationException("Operator not supported: " + operator);
    }
  }

  private boolean isLambdaMemberReference(Bson bson) {
    BsonDocument bsonDocument = bson.toBsonDocument();
    if (bsonDocument.containsKey(ODATA_MEMBER_IS_LAMBDA_PROPERTY)) {
      return bsonDocument.get(ODATA_MEMBER_IS_LAMBDA_PROPERTY).asBoolean().getValue();
    }
    return false;
  }

  /** Context for element matching in MongoDB. */
  public static class ElementMatchContext {
    private final String property;
    private final boolean multipleElemMatch;

    /**
     * Creates a new element match context.
     *
     * @param property the property name
     * @param multipleElemMatch whether multiple element matching is required
     */
    public ElementMatchContext(String property, boolean multipleElemMatch) {
      this.property = property;
      this.multipleElemMatch = multipleElemMatch;
    }

    /**
     * Returns the property name.
     *
     * @return the property name
     */
    public String getProperty() {
      return property;
    }

    /**
     * Returns whether multiple element matching is required.
     *
     * @return true if multiple element matching is required, false otherwise
     */
    public boolean isMultipleElemMatch() {
      return multipleElemMatch;
    }

    @Override
    /** equals method. */
    public boolean equals(Object o) {
      if (this == o) return true;
      if (o == null || getClass() != o.getClass()) return false;
      ElementMatchContext that = (ElementMatchContext) o;
      return multipleElemMatch == that.multipleElemMatch && Objects.equals(property, that.property);
    }

    @Override
    /** hashCode method. */
    public int hashCode() {
      return Objects.hash(property, multipleElemMatch);
    }

    @Override
    /** toString method. */
    public String toString() {
      return "ElementMatchContext{"
          + "property='"
          + property
          + '\''
          + ", multipleElemMatch="
          + multipleElemMatch
          + '}';
    }

    /**
     * Creates a new builder for ElementMatchContext.
     *
     * @return the builder
     */
    public static Builder builder() {
      return new Builder();
    }

    /** Builder for ElementMatchContext. */
    public static class Builder {
      private String property;
      private boolean multipleElemMatch;

      /**
       * Sets the property name.
       *
       * @param property the property name
       * @return the builder
       */
      public Builder withProperty(String property) {
        this.property = property;
        return this;
      }

      /**
       * Sets whether multiple element matching is required.
       *
       * @param multipleElemMatch whether multiple element matching is required
       * @return the builder
       */
      public Builder withMultipleElemMatch(boolean multipleElemMatch) {
        this.multipleElemMatch = multipleElemMatch;
        return this;
      }

      /**
       * Builds the ElementMatchContext.
       *
       * @return the element match context
       */
      public ElementMatchContext build() {
        return new ElementMatchContext(property, multipleElemMatch);
      }
    }
  }

  /** Enumeration of lambda expression types. */
  public enum LambdaType {
    /** Represents an ALL lambda expression. */
    ALL,
    /** Represents an ANY lambda expression. */
    ANY
  }

  /** Represents a leaf node in a lambda expression. */
  public static class LambdaLeaf {
    private final Bson bson;
    private final LambdaType lambdaType;
    private final ElementMatchContext elementMatchContext;

    /**
     * Creates a new lambda leaf.
     *
     * @param bson the BSON expression
     * @param lambdaType the lambda type
     * @param elementMatchContext the element match context
     */
    public LambdaLeaf(Bson bson, LambdaType lambdaType, ElementMatchContext elementMatchContext) {
      this.bson = bson;
      this.lambdaType = lambdaType;
      this.elementMatchContext = elementMatchContext;
    }

    /**
     * Returns the BSON expression.
     *
     * @return the BSON expression
     */
    public Bson getBson() {
      return bson;
    }

    /**
     * Returns the lambda type.
     *
     * @return the lambda type
     */
    public LambdaType getLambdaType() {
      return lambdaType;
    }

    /**
     * Returns the element match context.
     *
     * @return the element match context
     */
    public ElementMatchContext getElementMatchContext() {
      return elementMatchContext;
    }

    @Override
    /** equals method. */
    public boolean equals(Object o) {
      if (this == o) return true;
      if (o == null || getClass() != o.getClass()) return false;
      LambdaLeaf that = (LambdaLeaf) o;
      return Objects.equals(bson, that.getBson())
          && lambdaType == that.getLambdaType()
          && Objects.equals(elementMatchContext, that.getElementMatchContext());
    }

    @Override
    /** hashCode method. */
    public int hashCode() {
      return Objects.hash(bson, lambdaType, elementMatchContext);
    }

    @Override
    /** toString method. */
    public String toString() {
      return "LambdaLeaf{"
          + "bson="
          + bson
          + ", lambdaType="
          + lambdaType
          + ", elementMatchContext="
          + elementMatchContext
          + '}';
    }

    /**
     * Creates a new builder for LambdaLeaf.
     *
     * @return the builder
     */
    public static Builder builder() {
      return new Builder();
    }

    /** Builder for LambdaLeaf. */
    public static class Builder {
      private Bson bson;
      private LambdaType lambdaType;
      private ElementMatchContext elementMatchContext;

      /**
       * Sets the BSON expression.
       *
       * @param bson the BSON expression
       * @return the builder
       */
      public Builder withBson(Bson bson) {
        this.bson = bson;
        return this;
      }

      /**
       * Sets the lambda type.
       *
       * @param lambdaType the lambda type
       * @return the builder
       */
      public Builder withLambdaType(LambdaType lambdaType) {
        this.lambdaType = lambdaType;
        return this;
      }

      /**
       * Sets the element match context.
       *
       * @param elementMatchContext the element match context
       * @return the builder
       */
      public Builder withElementMatchContext(ElementMatchContext elementMatchContext) {
        this.elementMatchContext = elementMatchContext;
        return this;
      }

      /**
       * Builds the LambdaLeaf.
       *
       * @return the lambda leaf
       */
      public LambdaLeaf build() {
        return new LambdaLeaf(bson, lambdaType, elementMatchContext);
      }
    }
  }

  /** Context for the MongoFilterVisitor. */
  public static class MongoFilterVisitorContext {
    private final boolean isLambdaAnyContext;
    private final Map<String, LambdaLeaf> lambdaVariableAliases;
    private final boolean isExprMode;
    private final ElementMatchContext elementMatchContext;
    private final boolean isLambdaAllContext;
    private final boolean isRootContext;

    /**
     * Creates a new visitor context.
     *
     * @param isLambdaAnyContext whether it's an ANY lambda context
     * @param lambdaVariableAliases map of lambda variable aliases
     * @param isExprMode whether it's in expression mode
     * @param elementMatchContext the element match context
     * @param isLambdaAllContext whether it's an ALL lambda context
     * @param isRootContext whether it's the root context
     */
    public MongoFilterVisitorContext(
        boolean isLambdaAnyContext,
        Map<String, LambdaLeaf> lambdaVariableAliases,
        boolean isExprMode,
        ElementMatchContext elementMatchContext,
        boolean isLambdaAllContext,
        boolean isRootContext) {
      this.isLambdaAnyContext = isLambdaAnyContext;
      this.lambdaVariableAliases = lambdaVariableAliases;
      this.isExprMode = isExprMode;
      this.elementMatchContext = elementMatchContext;
      this.isLambdaAllContext = isLambdaAllContext;
      this.isRootContext = isRootContext;
    }

    /**
     * Returns whether it's an ANY lambda context.
     *
     * @return true if it's an ANY lambda context, false otherwise
     */
    public boolean isLambdaAnyContext() {
      return isLambdaAnyContext;
    }

    /**
     * Returns the map of lambda variable aliases.
     *
     * @return the lambda variable aliases
     */
    public Map<String, LambdaLeaf> getLambdaVariableAliases() {
      return lambdaVariableAliases;
    }

    /**
     * Returns whether it's in expression mode.
     *
     * @return true if it's in expression mode, false otherwise
     */
    public boolean isExprMode() {
      return isExprMode;
    }

    /**
     * Returns the element match context.
     *
     * @return the element match context
     */
    public ElementMatchContext getElementMatchContext() {
      return elementMatchContext;
    }

    /**
     * Returns whether it's an ALL lambda context.
     *
     * @return true if it's an ALL lambda context, false otherwise
     */
    public boolean isLambdaAllContext() {
      return isLambdaAllContext;
    }

    /**
     * Returns whether it's the root context.
     *
     * @return true if it's the root context, false otherwise
     */
    public boolean isRootContext() {
      return isRootContext;
    }

    @Override
    /** equals method. */
    public boolean equals(Object o) {
      if (this == o) return true;
      if (o == null || getClass() != o.getClass()) return false;
      MongoFilterVisitorContext that = (MongoFilterVisitorContext) o;
      return isLambdaAnyContext == that.isLambdaAnyContext
          && isExprMode == that.isExprMode
          && isLambdaAllContext == that.isLambdaAllContext
          && isRootContext == that.isRootContext
          && Objects.equals(lambdaVariableAliases, that.lambdaVariableAliases)
          && Objects.equals(elementMatchContext, that.elementMatchContext);
    }

    @Override
    /** hashCode method. */
    public int hashCode() {
      return Objects.hash(
          isLambdaAnyContext,
          lambdaVariableAliases,
          isExprMode,
          elementMatchContext,
          isLambdaAllContext,
          isRootContext);
    }

    @Override
    /** toString method. */
    public String toString() {
      return "MongoFilterVisitorContext{"
          + "isLambdaAnyContext="
          + isLambdaAnyContext
          + ", lambdaVariableAliases="
          + lambdaVariableAliases
          + ", isExprMode="
          + isExprMode
          + ", elementMatchContext="
          + elementMatchContext
          + ", isLambdaAllContext="
          + isLambdaAllContext
          + ", isRootContext="
          + isRootContext
          + '}';
    }

    /**
     * Returns the parent lambda variable name.
     *
     * @return the parent lambda variable, or null if not available
     */
    public String parentLambdaVariable() {
      return lambdaVariableAliases == null || lambdaVariableAliases.size() < 2
          ? null
          : lambdaVariableAliases.entrySet().stream()
              .skip(lambdaVariableAliases.size() - 2)
              .map(Map.Entry::getKey)
              .findFirst()
              .get();
    }

    /**
     * Returns the last lambda variable name.
     *
     * @return the last lambda variable, or null if not available
     */
    public String lastLambdaVariable() {
      return lambdaVariableAliases == null || lambdaVariableAliases.isEmpty()
          ? null
          : lambdaVariableAliases.entrySet().stream()
              .skip(lambdaVariableAliases.size() - 1)
              .map(Map.Entry::getKey)
              .findFirst()
              .get();
    }

    /**
     * Returns whether it's a nested ALL lambda context.
     *
     * @return true if it's a nested ALL lambda context, false otherwise
     */
    public boolean isNestedLambdaAllContext() {
      // TODO rename it to is any
      return lambdaVariableAliases != null
          && !lambdaVariableAliases.isEmpty()
          && lambdaVariableAliases.entrySet().stream()
              .anyMatch(entry -> LambdaType.ALL.equals(entry.getValue().getLambdaType()));
    }

    /**
     * Returns whether it's a nested element match context.
     *
     * @return true if it's a nested element match context, false otherwise
     */
    public boolean isNestedElementMatchContext() {
      return lambdaVariableAliases != null
          && !lambdaVariableAliases.isEmpty()
          && lambdaVariableAliases.entrySet().stream()
                  .filter(entry -> entry.getValue().getElementMatchContext() != null)
                  .count()
              > 1;
    }

    /**
     * Returns whether there is at least one element match context on the current branch.
     *
     * @return true if there is an element match context, false otherwise
     */
    public boolean isAtLeastOneElementMatchContextOnBranch() {
      return lambdaVariableAliases != null
          && !lambdaVariableAliases.isEmpty()
          && lambdaVariableAliases.entrySet().stream()
              .anyMatch(entry -> entry.getValue().getElementMatchContext() != null);
    }

    /**
     * Enriches the field path with the root path if necessary.
     *
     * @param field the field name
     * @return the enriched field path
     */
    public String enrichFieldPathWithRootPathIfNecessary(String field) {
      return lambdaVariableAliases == null || lambdaVariableAliases.size() < 2
          ? field
          : lambdaVariableAliases.entrySet().stream()
                  .limit(lambdaVariableAliases.size() - 1)
                  .map(entry -> extractField(entry.getValue().getBson()))
                  .collect(Collectors.joining("."))
              + "."
              + field;
    }

    /**
     * Enriches the field path with the root path.
     *
     * @param field the field name
     * @return the enriched field path
     */
    public String enrichFieldPathWithRootPath(String field) {
      return lambdaVariableAliases == null || lambdaVariableAliases.isEmpty()
          ? field
          : lambdaVariableAliases.entrySet().stream()
                  .map(entry -> extractField(entry.getValue().getBson()))
                  .collect(Collectors.joining("."))
              + "."
              + field;
    }

    /**
     * Resolves the full EDM path for the given member.
     *
     * @param member the member
     * @return the full EDM path
     */
    public String resolveFullEdmPathForMember(Member member) {
      String path = resolveFullPathForMember(member);
      return path.replace(".", "/");
    }

    /**
     * Resolves the full path for the given member.
     *
     * @param member the member
     * @return the full path
     */
    public String resolveFullPathForMember(Member member) {
      Iterator<UriResource> it = member.getResourcePath().getUriResourceParts().iterator();
      StringBuilder sb = new StringBuilder();
      boolean noneRootNode = false;
      while (it.hasNext()) {
        UriResource path = it.next();
        String value = null;
        if (path instanceof UriResourceLambdaVariable) {
          UriResourceLambdaVariable variable = (UriResourceLambdaVariable) path;
          value = resolveFullPathForLambdaVariable(variable.getVariableName());
        } else if (path instanceof UriResourceProperty) {
          UriResourceProperty property = (UriResourceProperty) path;
          value = property.getProperty().getName();
        } else if (path instanceof UriResourceNavigation) {
          UriResourceNavigation navigation = (UriResourceNavigation) path;
          value = navigation.getProperty().getName();
        }
        if (value == null) {
          break;
        }
        if (noneRootNode) {
          sb.append(".");
        }
        sb.append(value);
        noneRootNode = true;
      }
      return sb.toString();
    }

    /**
     * Resolves the full path for the given lambda variable.
     *
     * @param lambdaVariable the lambda variable name
     * @return the full path
     */
    public String resolveFullPathForLambdaVariable(String lambdaVariable) {
      StringBuilder sb = new StringBuilder();
      Iterator<Map.Entry<String, LambdaLeaf>> it = lambdaVariableAliases.entrySet().iterator();
      boolean noneRootNode = false;
      while (it.hasNext()) {
        Map.Entry<String, LambdaLeaf> entry = it.next();
        if (noneRootNode) {
          sb.append(".");
        }
        sb.append(
            entry
                .getValue()
                .getBson()
                .toBsonDocument()
                .get(ODATA_MEMBER_EDM_PROPERTY)
                .asString()
                .getValue());
        if (entry.getKey().equals(lambdaVariable)) {
          break;
        }
        noneRootNode = true;
      }
      return sb.toString();
    }

    /**
     * Returns whether it's an element match context.
     *
     * @return true if it's an element match context, false otherwise
     */
    public boolean isElementMatchContext() {
      return elementMatchContext != null;
    }

    /**
     * Creates a new builder for MongoFilterVisitorContext.
     *
     * @return the builder
     */
    public static MongoFilterVisitorContextBuilder builder() {
      return new MongoFilterVisitorContextBuilder();
    }

    /** Builder for MongoFilterVisitorContext. */
    public static class MongoFilterVisitorContextBuilder {
      private boolean isLambdaAnyContext;
      private Map<String, LambdaLeaf> lambdaVariableAliases;
      private boolean isExprMode;
      private ElementMatchContext elementMatchContext;
      private boolean isLambdaAllContext;
      private boolean isRootContext;

      /**
       * Sets whether it's an ANY lambda context.
       *
       * @param isLambdaAnyContext whether it's an ANY lambda context
       * @return the builder
       */
      public MongoFilterVisitorContextBuilder isLambdaAnyContext(boolean isLambdaAnyContext) {
        this.isLambdaAnyContext = isLambdaAnyContext;
        return this;
      }

      /**
       * Sets the lambda variable aliases.
       *
       * @param lambdaVariableAliases map of lambda variable aliases
       * @return the builder
       */
      public MongoFilterVisitorContextBuilder lambdaVariableAliases(
          Map<String, LambdaLeaf> lambdaVariableAliases) {
        this.lambdaVariableAliases = lambdaVariableAliases;
        return this;
      }

      /**
       * Sets whether it's in expression mode.
       *
       * @param isExprMode whether it's in expression mode
       * @return the builder
       */
      public MongoFilterVisitorContextBuilder isExprMode(boolean isExprMode) {
        this.isExprMode = isExprMode;
        return this;
      }

      /**
       * Sets the element match context.
       *
       * @param elementMatchContext the element match context
       * @return the builder
       */
      public MongoFilterVisitorContextBuilder elementMatchContext(
          ElementMatchContext elementMatchContext) {
        this.elementMatchContext = elementMatchContext;
        return this;
      }

      /**
       * Sets whether it's an ALL lambda context.
       *
       * @param isLambdaAllContext whether it's an ALL lambda context
       * @return the builder
       */
      public MongoFilterVisitorContextBuilder isLambdaAllContext(boolean isLambdaAllContext) {
        this.isLambdaAllContext = isLambdaAllContext;
        return this;
      }

      /**
       * Sets whether it's the root context.
       *
       * @param isRootContext whether it's the root context
       * @return the builder
       */
      public MongoFilterVisitorContextBuilder isRootContext(boolean isRootContext) {
        this.isRootContext = isRootContext;
        return this;
      }

      /**
       * Builds the MongoFilterVisitorContext.
       *
       * @return the visitor context
       */
      public MongoFilterVisitorContext build() {
        return new MongoFilterVisitorContext(
            isLambdaAnyContext,
            lambdaVariableAliases,
            isExprMode,
            elementMatchContext,
            isLambdaAllContext,
            isRootContext);
      }
    }
  }

  private static class ExpressionOperantRequiredException extends RuntimeException {
    /** ExpressionOperantRequiredException constructor. */
    public ExpressionOperantRequiredException(String message, Throwable cause) {
      super(message, cause);
    }

    /** ExpressionOperantRequiredException constructor. */
    public ExpressionOperantRequiredException(String message) {
      super(message);
    }
  }

  private static class ElementMatchOperantRequiredException extends RuntimeException {

    /** ElementMatchOperantRequiredException constructor. */
    public ElementMatchOperantRequiredException(String message) {
      super(message);
    }
  }

  private static class MultipleElementMatchOperantRequiredException extends RuntimeException {

    /** MultipleElementMatchOperantRequiredException constructor. */
    public MultipleElementMatchOperantRequiredException(String message) {
      super(message);
    }
  }
}
