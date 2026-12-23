package com.github.starnowski.jamolingo.core.operators.key;

import static com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitor.CUSTOM_LITERAL_VALUE_PROPERTY;

import com.github.starnowski.jamolingo.core.api.EdmPropertyMongoPathResolver;
import com.github.starnowski.jamolingo.core.context.DefaultEdmMongoContextFacade;
import com.github.starnowski.jamolingo.core.context.MongoPathResolution;
import com.github.starnowski.jamolingo.core.operators.filter.DefaultLiteralToBsonConverter;
import com.github.starnowski.jamolingo.core.operators.filter.DefaultMongoFilterVisitorCommonContext;
import com.github.starnowski.jamolingo.core.operators.filter.DefaultODataToBsonConverter;
import com.github.starnowski.jamolingo.core.operators.filter.LiteralToBsonConverter;
import com.github.starnowski.jamolingo.core.operators.filter.MongoFilterVisitorCommonContext;
import com.github.starnowski.jamolingo.core.operators.filter.ODataToBsonConverter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.apache.olingo.commons.api.edm.EdmEntityType;
import org.apache.olingo.commons.api.edm.EdmKeyPropertyRef;
import org.apache.olingo.commons.api.edm.EdmProperty;
import org.apache.olingo.commons.api.edm.EdmType;
import org.apache.olingo.commons.api.http.HttpStatusCode;
import org.apache.olingo.server.api.ODataApplicationException;
import org.apache.olingo.server.api.uri.UriInfo;
import org.apache.olingo.server.api.uri.UriParameter;
import org.apache.olingo.server.api.uri.UriResource;
import org.apache.olingo.server.api.uri.UriResourceEntitySet;
import org.apache.olingo.server.api.uri.queryoption.AliasQueryOption;
import org.apache.olingo.server.api.uri.queryoption.expression.Expression;
import org.apache.olingo.server.api.uri.queryoption.expression.ExpressionVisitException;
import org.apache.olingo.server.api.uri.queryoption.expression.ExpressionVisitor;
import org.apache.olingo.server.api.uri.queryoption.expression.Literal;
import org.apache.olingo.server.api.uri.queryoption.expression.Unary;
import org.apache.olingo.server.api.uri.queryoption.expression.UnaryOperatorKind;
import org.bson.BsonString;
import org.bson.Document;
import org.bson.conversions.Bson;

/**
 * Parser that translates OData v4 / v4.01 entity key predicates into MongoDB $match aggregation
 * stages and raw BSON filter documents. Reuses {@link EdmPropertyMongoPathResolver}, {@link
 * LiteralToBsonConverter}, and {@link ODataToBsonConverter} so key-predicate lookups stay
 * consistent with $filter translation.
 */
public class ODataKeyPredicatesToMongoMatchParser {

  /**
   * Parses key predicates from the root {@link UriResourceEntitySet} of the given {@link UriInfo}
   * using default path resolution and converters.
   *
   * @param uriInfo the parsed OData URI information
   * @return the key predicate operator result, or an empty result if no root key predicates exist
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(UriInfo uriInfo) throws ODataApplicationException {
    return parse(uriInfo, DefaultEdmMongoContextFacade.builder().build());
  }

  /**
   * Parses key predicates from the root {@link UriResourceEntitySet} of the given {@link UriInfo}
   * using the specified path resolver and default converters.
   *
   * @param uriInfo the parsed OData URI information
   * @param edmMongoContextFacade the path resolver mapping EDM paths to MongoDB paths
   * @return the key predicate operator result, or an empty result if no root key predicates exist
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(
      UriInfo uriInfo, EdmPropertyMongoPathResolver edmMongoContextFacade)
      throws ODataApplicationException {
    return parse(
        uriInfo, edmMongoContextFacade, DefaultMongoFilterVisitorCommonContext.builder().build());
  }

  /**
   * Parses key predicates from the root {@link UriResourceEntitySet} of the given {@link UriInfo}
   * using the specified path resolver and converter context.
   *
   * @param uriInfo the parsed OData URI information
   * @param edmMongoContextFacade the path resolver mapping EDM paths to MongoDB paths
   * @param commonContext the common converter context providing literal and BSON converters
   * @return the key predicate operator result, or an empty result if no root key predicates exist
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(
      UriInfo uriInfo,
      EdmPropertyMongoPathResolver edmMongoContextFacade,
      MongoFilterVisitorCommonContext commonContext)
      throws ODataApplicationException {
    if (uriInfo == null) {
      throw new IllegalArgumentException("UriInfo cannot be null");
    }
    if (edmMongoContextFacade == null) {
      throw new IllegalArgumentException("edmMongoContextFacade cannot be null");
    }
    List<UriResource> resourceParts = uriInfo.getUriResourceParts();
    if (resourceParts == null || resourceParts.isEmpty()) {
      return DefaultKeyPredicateOperatorResult.empty();
    }
    UriResource firstResource = resourceParts.get(0);
    if (!(firstResource instanceof UriResourceEntitySet)) {
      return DefaultKeyPredicateOperatorResult.empty();
    }
    UriResourceEntitySet entitySet = (UriResourceEntitySet) firstResource;
    return parse(
        entitySet.getEntityType(),
        entitySet.getKeyPredicates(),
        uriInfo,
        edmMongoContextFacade,
        commonContext);
  }

  /**
   * Parses key predicates from the given {@link UriResourceEntitySet} using default path resolution
   * and converters.
   *
   * @param entitySet the OData entity set URI resource
   * @return the key predicate operator result, or an empty result if no key predicates exist
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(UriResourceEntitySet entitySet)
      throws ODataApplicationException {
    return parse(entitySet, DefaultEdmMongoContextFacade.builder().build());
  }

  /**
   * Parses key predicates from the given {@link UriResourceEntitySet} using the specified path
   * resolver and default converters.
   *
   * @param entitySet the OData entity set URI resource
   * @param edmMongoContextFacade the path resolver mapping EDM paths to MongoDB paths
   * @return the key predicate operator result, or an empty result if no key predicates exist
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(
      UriResourceEntitySet entitySet, EdmPropertyMongoPathResolver edmMongoContextFacade)
      throws ODataApplicationException {
    return parse(
        entitySet, edmMongoContextFacade, DefaultMongoFilterVisitorCommonContext.builder().build());
  }

  /**
   * Parses key predicates from the given {@link UriResourceEntitySet} using the specified path
   * resolver and converter context.
   *
   * @param entitySet the OData entity set URI resource
   * @param edmMongoContextFacade the path resolver mapping EDM paths to MongoDB paths
   * @param commonContext the common converter context providing literal and BSON converters
   * @return the key predicate operator result, or an empty result if no key predicates exist
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(
      UriResourceEntitySet entitySet,
      EdmPropertyMongoPathResolver edmMongoContextFacade,
      MongoFilterVisitorCommonContext commonContext)
      throws ODataApplicationException {
    if (entitySet == null) {
      throw new IllegalArgumentException("UriResourceEntitySet cannot be null");
    }
    return parse(
        entitySet.getEntityType(),
        entitySet.getKeyPredicates(),
        null,
        edmMongoContextFacade,
        commonContext);
  }

  /**
   * Parses the given entity key predicates using default path resolution and converters.
   *
   * @param entityType the EDM entity type declaring the key properties
   * @param keyPredicates the list of OData key predicate parameters
   * @return the key predicate operator result, or an empty result if keyPredicates is null or empty
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(
      EdmEntityType entityType, List<UriParameter> keyPredicates) throws ODataApplicationException {
    return parse(entityType, keyPredicates, DefaultEdmMongoContextFacade.builder().build());
  }

  /**
   * Parses the given entity key predicates using the specified path resolver and default
   * converters.
   *
   * @param entityType the EDM entity type declaring the key properties
   * @param keyPredicates the list of OData key predicate parameters
   * @param edmMongoContextFacade the path resolver mapping EDM paths to MongoDB paths
   * @return the key predicate operator result, or an empty result if keyPredicates is null or empty
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(
      EdmEntityType entityType,
      List<UriParameter> keyPredicates,
      EdmPropertyMongoPathResolver edmMongoContextFacade)
      throws ODataApplicationException {
    return parse(
        entityType,
        keyPredicates,
        null,
        edmMongoContextFacade,
        DefaultMongoFilterVisitorCommonContext.builder().build());
  }

  /**
   * Parses the given entity key predicates using the specified path resolver and BSON value
   * converter.
   *
   * @param entityType the EDM entity type declaring the key properties
   * @param keyPredicates the list of OData key predicate parameters
   * @param edmMongoContextFacade the path resolver mapping EDM paths to MongoDB paths
   * @param oDataToBsonConverter the converter for transforming OData literal values to BSON values
   * @return the key predicate operator result, or an empty result if keyPredicates is null or empty
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(
      EdmEntityType entityType,
      List<UriParameter> keyPredicates,
      EdmPropertyMongoPathResolver edmMongoContextFacade,
      ODataToBsonConverter oDataToBsonConverter)
      throws ODataApplicationException {
    DefaultMongoFilterVisitorCommonContext.Builder contextBuilder =
        DefaultMongoFilterVisitorCommonContext.builder();
    if (oDataToBsonConverter != null) {
      contextBuilder.withODataToBsonConverter(oDataToBsonConverter);
    }
    return parse(entityType, keyPredicates, null, edmMongoContextFacade, contextBuilder.build());
  }

  /**
   * Parses the given entity key predicates using the specified path resolver and common converter
   * context.
   *
   * @param entityType the EDM entity type declaring the key properties
   * @param keyPredicates the list of OData key predicate parameters
   * @param edmMongoContextFacade the path resolver mapping EDM paths to MongoDB paths
   * @param commonContext the common converter context providing literal and BSON converters
   * @return the key predicate operator result, or an empty result if keyPredicates is null or empty
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(
      EdmEntityType entityType,
      List<UriParameter> keyPredicates,
      EdmPropertyMongoPathResolver edmMongoContextFacade,
      MongoFilterVisitorCommonContext commonContext)
      throws ODataApplicationException {
    return parse(entityType, keyPredicates, null, edmMongoContextFacade, commonContext);
  }

  /**
   * Parses the given entity key predicates using the specified URI info (for alias lookup), path
   * resolver, and common converter context.
   *
   * @param entityType the EDM entity type declaring the key properties
   * @param keyPredicates the list of OData key predicate parameters
   * @param uriInfo optional URI info used to resolve parameter aliases when not embedded on the
   *     UriParameter expression
   * @param edmMongoContextFacade the path resolver mapping EDM paths to MongoDB paths
   * @param commonContext the common converter context providing literal and BSON converters
   * @return the key predicate operator result, or an empty result if keyPredicates is null or empty
   * @throws ODataApplicationException if a key property or key literal is invalid
   */
  public KeyPredicateOperatorResult parse(
      EdmEntityType entityType,
      List<UriParameter> keyPredicates,
      UriInfo uriInfo,
      EdmPropertyMongoPathResolver edmMongoContextFacade,
      MongoFilterVisitorCommonContext commonContext)
      throws ODataApplicationException {
    if (edmMongoContextFacade == null) {
      throw new IllegalArgumentException("edmMongoContextFacade cannot be null");
    }
    if (keyPredicates == null || keyPredicates.isEmpty()) {
      return DefaultKeyPredicateOperatorResult.empty();
    }
    if (entityType == null) {
      throw new IllegalArgumentException(
          "EdmEntityType cannot be null when keyPredicates is non-empty");
    }

    MongoFilterVisitorCommonContext effectiveCommonContext =
        commonContext != null
            ? commonContext
            : DefaultMongoFilterVisitorCommonContext.builder().build();
    LiteralToBsonConverter literalConverter =
        effectiveCommonContext.literalToBsonConverter() != null
            ? effectiveCommonContext.literalToBsonConverter()
            : new DefaultLiteralToBsonConverter();
    ODataToBsonConverter bsonConverter =
        effectiveCommonContext.oDataToBsonConverter() != null
            ? effectiveCommonContext.oDataToBsonConverter()
            : new DefaultODataToBsonConverter();

    List<Document> conditions = new ArrayList<>(keyPredicates.size());
    Set<String> usedMongoProperties = new LinkedHashSet<>();
    Set<String> seenKeyNames = new HashSet<>();

    for (UriParameter param : keyPredicates) {
      if (param == null) {
        throw badRequest("Key predicate parameter cannot be null.");
      }
      String paramName = param.getName();
      if (paramName == null || paramName.isBlank()) {
        throw badRequest("Key predicate parameter name cannot be null or blank.");
      }
      if (!seenKeyNames.add(paramName)) {
        throw badRequest("Duplicate key predicate property '" + paramName + "'.");
      }

      EdmKeyPropertyRef keyRef = resolveKeyPropertyRef(entityType, paramName);
      if (keyRef == null || keyRef.getProperty() == null) {
        String entityTypeName =
            entityType.getFullQualifiedName() != null
                ? entityType.getFullQualifiedName().getFullQualifiedNameAsString()
                : entityType.getName();
        throw badRequest(
            "Unknown key property '" + paramName + "' for entity type '" + entityTypeName + "'.");
      }

      EdmProperty edmProperty = keyRef.getProperty();
      String edmPath = keyRef.getName() != null ? keyRef.getName() : edmProperty.getName();
      MongoPathResolution pathResolution =
          edmMongoContextFacade.resolveMongoPathForEDMPath(edmPath);
      if (pathResolution == null
          || pathResolution.getMongoPath() == null
          || pathResolution.getMongoPath().isEmpty()) {
        throw badRequest("Could not resolve MongoDB path for key property '" + edmPath + "'.");
      }
      String mongoPath = pathResolution.getMongoPath();

      Literal literal = resolveLiteral(param, edmProperty, uriInfo);
      Bson literalBson = literalConverter.convert(literal);
      Object rawValue = extractLiteralValue(literalBson);
      if (rawValue == null) {
        throw badRequest("Key predicate value for property '" + paramName + "' cannot be null.");
      }

      String edmTypeName =
          edmProperty.getType() != null && edmProperty.getType().getFullQualifiedName() != null
              ? edmProperty.getType().getFullQualifiedName().getFullQualifiedNameAsString()
              : null;

      if (literalConverter instanceof DefaultLiteralToBsonConverter
          && "Edm.String".equals(edmTypeName)
          && !(rawValue instanceof String)
          && !(rawValue instanceof BsonString)) {
        throw badRequest(
            "Invalid Edm.String literal '"
                + literal.getText()
                + "' for key property '"
                + paramName
                + "'.");
      }

      String targetType =
          pathResolution.getType() != null && !pathResolution.getType().isBlank()
              ? pathResolution.getType()
              : edmTypeName;

      Object convertedValue;
      try {
        convertedValue = bsonConverter.toBsonValue(rawValue, targetType);
      } catch (IllegalArgumentException | DateTimeParseException ex) {
        throw badRequest(
            "Invalid value '"
                + literal.getText()
                + "' for key property '"
                + paramName
                + "' (expected type '"
                + targetType
                + "'): "
                + ex.getMessage(),
            ex);
      }

      if (convertedValue == null) {
        throw badRequest("Key predicate value for property '" + paramName + "' cannot be null.");
      }

      conditions.add(new Document(mongoPath, convertedValue));
      usedMongoProperties.add(mongoPath);
    }

    Document queryObject =
        conditions.size() == 1 ? conditions.get(0) : new Document("$and", conditions);
    Document stageObject = new Document("$match", queryObject);

    return DefaultKeyPredicateOperatorResult.builder()
        .withQueryObject(queryObject)
        .withStageObject(stageObject)
        .withUsedMongoDocumentProperties(usedMongoProperties)
        .build();
  }

  private static EdmKeyPropertyRef resolveKeyPropertyRef(
      EdmEntityType entityType, String paramName) {
    EdmKeyPropertyRef keyRef = entityType.getKeyPropertyRef(paramName);
    if (keyRef != null) {
      return keyRef;
    }
    List<EdmKeyPropertyRef> keyRefs = entityType.getKeyPropertyRefs();
    if (keyRefs != null) {
      for (EdmKeyPropertyRef ref : keyRefs) {
        if (ref != null && (paramName.equals(ref.getName()) || paramName.equals(ref.getAlias()))) {
          return ref;
        }
      }
    }
    return null;
  }

  private static Literal resolveLiteral(
      UriParameter param, EdmProperty edmProperty, UriInfo uriInfo)
      throws ODataApplicationException {
    String paramName = param.getName();
    String aliasName = param.getAlias();
    String text = param.getText();
    if (aliasName == null && text != null && text.startsWith("@")) {
      aliasName = text;
    }

    Expression expression = param.getExpression();
    if (expression != null) {
      Literal extracted = extractLiteralFromExpression(expression, edmProperty.getType());
      if (extracted != null) {
        return extracted;
      }
    }

    if (aliasName != null) {
      String aliasText = resolveAliasText(aliasName, uriInfo);
      if (aliasText == null) {
        throw badRequest(
            "Unresolved parameter alias '" + aliasName + "' for key property '" + paramName + "'.");
      }
      return new KeyLiteral(aliasText, edmProperty.getType());
    }

    if (text == null) {
      throw badRequest("Key predicate value for property '" + paramName + "' cannot be null.");
    }
    return new KeyLiteral(text, edmProperty.getType());
  }

  private static Literal extractLiteralFromExpression(Expression expression, EdmType edmType) {
    if (expression instanceof Literal) {
      return (Literal) expression;
    }
    if (expression instanceof Unary) {
      Unary unary = (Unary) expression;
      if (unary.getOperator() == UnaryOperatorKind.MINUS && unary.getOperand() instanceof Literal) {
        Literal operand = (Literal) unary.getOperand();
        return new KeyLiteral("-" + operand.getText(), edmType);
      }
    }
    return null;
  }

  private static String resolveAliasText(String aliasName, UriInfo uriInfo) {
    if (uriInfo == null) {
      return null;
    }
    String value = uriInfo.getValueForAlias(aliasName);
    if (value != null) {
      return value;
    }
    List<AliasQueryOption> aliases = uriInfo.getAliases();
    if (aliases != null) {
      for (AliasQueryOption alias : aliases) {
        if (alias != null && aliasName.equals(alias.getName())) {
          return alias.getText();
        }
      }
    }
    return null;
  }

  private static Object extractLiteralValue(Bson literalBson) {
    if (literalBson == null) {
      return null;
    }
    if (literalBson instanceof Document) {
      return ((Document) literalBson).get(CUSTOM_LITERAL_VALUE_PROPERTY);
    }
    return literalBson.toBsonDocument().get(CUSTOM_LITERAL_VALUE_PROPERTY);
  }

  private static ODataApplicationException badRequest(String message) {
    return new ODataApplicationException(
        message, HttpStatusCode.BAD_REQUEST.getStatusCode(), Locale.ENGLISH);
  }

  private static ODataApplicationException badRequest(String message, Throwable cause) {
    return new ODataApplicationException(
        message, HttpStatusCode.BAD_REQUEST.getStatusCode(), Locale.ENGLISH, cause);
  }

  private static final class KeyLiteral implements Literal {

    private final String text;
    private final EdmType type;

    private KeyLiteral(String text, EdmType type) {
      this.text = text;
      this.type = type;
    }

    @Override
    public String getText() {
      return text;
    }

    @Override
    public EdmType getType() {
      return type;
    }

    @Override
    public <T> T accept(ExpressionVisitor<T> visitor)
        throws ExpressionVisitException, ODataApplicationException {
      return visitor.visitLiteral(this);
    }

    @Override
    public String toString() {
      return text;
    }
  }
}
