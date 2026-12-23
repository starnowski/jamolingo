package com.github.starnowski.jamolingo.core.operators.filter;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import org.bson.BsonBoolean;
import org.bson.BsonDecimal128;
import org.bson.BsonDouble;
import org.bson.BsonInt32;
import org.bson.BsonInt64;
import org.bson.BsonNull;
import org.bson.BsonObjectId;
import org.bson.BsonString;
import org.bson.types.Binary;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;

/** Converter that transforms OData literal values into BSON-compatible objects. */
public class DefaultODataToBsonConverter implements ODataToBsonConverter {

  /**
   * Converts a Java Object into the correct BSON-typed object based on the given OData EDM type or
   * mapped MongoDB type hint (such as "ObjectId" or "objectId").
   *
   * @param value The object value.
   * @param type The OData EDM type (e.g. "Edm.Int32", "Edm.Guid") or mapped MongoDB type hint (e.g.
   *     "ObjectId").
   * @return An Object suitable for MongoDB (e.g. Integer, Long, Boolean, Date, UUID, Binary,
   *     ObjectId).
   */
  @Override
  public Object toBsonValue(Object value, String type) {
    if (value == null || value instanceof BsonNull) {
      return null;
    }
    if (type == null) {
      return value;
    }
    if ("objectId".equalsIgnoreCase(type) || ObjectId.class.getName().equals(type)) {
      return toObjectId(value);
    }
    if (value instanceof String) {
      return internalEDMValueToBsonValue((String) value, type);
    }
    if (value instanceof BsonString) {
      return internalEDMValueToBsonValue(((BsonString) value).asString().getValue(), type);
    }
    return convertNonStringValue(value, type);
  }

  private Object toObjectId(Object value) {
    if (value instanceof ObjectId) {
      return value;
    }
    if (value instanceof BsonObjectId) {
      return ((BsonObjectId) value).getValue();
    }
    String text;
    if (value instanceof String) {
      text = (String) value;
    } else if (value instanceof BsonString) {
      text = ((BsonString) value).getValue();
    } else {
      throw new IllegalArgumentException(
          "Cannot convert value of type " + value.getClass().getName() + " to MongoDB ObjectId");
    }
    if (!ObjectId.isValid(text)) {
      throw new IllegalArgumentException("Invalid MongoDB ObjectId hex string: '" + text + "'");
    }
    return new ObjectId(text);
  }

  private Object convertNonStringValue(Object value, String edmType) {
    switch (edmType) {
      case "Edm.Int64":
        if (value instanceof Long) {
          return value;
        }
        if (value instanceof BsonInt64) {
          return ((BsonInt64) value).getValue();
        }
        if (value instanceof Integer || value instanceof Short || value instanceof Byte) {
          return ((Number) value).longValue();
        }
        if (value instanceof BsonInt32) {
          return (long) ((BsonInt32) value).getValue();
        }
        throw new IllegalArgumentException("Invalid Edm.Int64 value: " + value);

      case "Edm.Int32":
        if (value instanceof Integer) {
          return value;
        }
        if (value instanceof BsonInt32) {
          return ((BsonInt32) value).getValue();
        }
        if (value instanceof Short || value instanceof Byte) {
          return ((Number) value).intValue();
        }
        if (value instanceof Long || value instanceof BsonInt64) {
          long longVal = value instanceof Long ? (Long) value : ((BsonInt64) value).getValue();
          if (longVal < Integer.MIN_VALUE || longVal > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Edm.Int32 value out of range: " + longVal);
          }
          return (int) longVal;
        }
        throw new IllegalArgumentException("Invalid Edm.Int32 value: " + value);

      case "Edm.Int16":
        return toIntInRange(value, Short.MIN_VALUE, Short.MAX_VALUE, "Edm.Int16");

      case "Edm.Byte":
        return toIntInRange(value, 0, 255, "Edm.Byte");

      case "Edm.SByte":
        return toIntInRange(value, Byte.MIN_VALUE, Byte.MAX_VALUE, "Edm.SByte");

      case "Edm.Boolean":
        if (value instanceof Boolean) {
          return value;
        }
        if (value instanceof BsonBoolean) {
          return ((BsonBoolean) value).getValue();
        }
        throw new IllegalArgumentException("Invalid Edm.Boolean value: " + value);

      case "Edm.Guid":
        if (value instanceof UUID) {
          return value;
        }
        throw new IllegalArgumentException("Invalid Edm.Guid value: " + value);

      case "Edm.Date":
      case "Edm.DateTimeOffset":
        if (value instanceof Date) {
          return value;
        }
        throw new IllegalArgumentException("Invalid " + edmType + " value: " + value);

      case "Edm.Binary":
      case "Edm.Stream":
        if (value instanceof Binary) {
          return value;
        }
        throw new IllegalArgumentException("Invalid " + edmType + " value: " + value);

      case "Edm.Decimal":
        if (value instanceof Decimal128 || value instanceof BsonDecimal128) {
          return value;
        }
        if (value instanceof Number
            || value instanceof BsonInt32
            || value instanceof BsonInt64
            || value instanceof BsonDouble) {
          return value;
        }
        throw new IllegalArgumentException("Invalid Edm.Decimal value: " + value);

      case "Edm.Single":
      case "Edm.Double":
        if (value instanceof Number
            || value instanceof BsonInt32
            || value instanceof BsonInt64
            || value instanceof BsonDouble) {
          return value;
        }
        throw new IllegalArgumentException("Invalid " + edmType + " value: " + value);

      default:
        return value;
    }
  }

  private Integer toIntInRange(Object value, int min, int max, String edmType) {
    long longVal;
    if (value instanceof Integer
        || value instanceof Short
        || value instanceof Byte
        || value instanceof Long) {
      longVal = ((Number) value).longValue();
    } else if (value instanceof BsonInt32) {
      longVal = ((BsonInt32) value).getValue();
    } else if (value instanceof BsonInt64) {
      longVal = ((BsonInt64) value).getValue();
    } else {
      throw new IllegalArgumentException("Invalid " + edmType + " value: " + value);
    }
    if (longVal < min || longVal > max) {
      throw new IllegalArgumentException(edmType + " value out of range: " + longVal);
    }
    return (int) longVal;
  }

  private Object internalEDMValueToBsonValue(String value, String edmType) {
    if (value == null || edmType == null) {
      return null;
    }

    switch (edmType) {
      case "Edm.String":
        return value;

      case "Edm.Boolean":
        if ("true".equalsIgnoreCase(value)) {
          return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
          return Boolean.FALSE;
        }
        throw new IllegalArgumentException("Invalid Edm.Boolean value: '" + value + "'");

      case "Edm.Int16":
        return toIntInRange(Integer.valueOf(value), Short.MIN_VALUE, Short.MAX_VALUE, "Edm.Int16");

      case "Edm.Byte":
        return toIntInRange(Integer.valueOf(value), 0, 255, "Edm.Byte");

      case "Edm.SByte":
        return toIntInRange(Integer.valueOf(value), Byte.MIN_VALUE, Byte.MAX_VALUE, "Edm.SByte");

      case "Edm.Int32":
        return Integer.valueOf(value);

      case "Edm.Int64":
        return Long.valueOf(value);

      case "Edm.Decimal":
        return Decimal128.parse(value);

      case "Edm.Single":
        return Float.valueOf(value);

      case "Edm.Double":
        return Double.valueOf(value);

      case "Edm.Guid":
        return UUID.fromString(value);

      case "Edm.Date":
        // Expecting yyyy-MM-dd
        LocalDate localDate = LocalDate.parse(value);
        return java.util.Date.from(localDate.atStartOfDay(ZoneOffset.UTC).toInstant());

      case "Edm.DateTimeOffset":
        // Expecting RFC3339/ISO 8601 (supports both Z and numeric timezone offsets)
        Instant instant = OffsetDateTime.parse(value).toInstant();
        return java.util.Date.from(instant);

      case "Edm.Binary":
        // Base64 encoded string
        return new Binary(Base64.getDecoder().decode(value));

      case "Edm.Stream":
        // For simplicity, store as raw binary
        return new Binary(value.getBytes(StandardCharsets.UTF_8));

        // TODO
        //            case "Edm.ComplexType":
        //                // Would require JSON -> Document mapping
        //                throw new UnsupportedOperationException("Complex types require JSON
        // parsing into Document");

      default:
        // Fallback: keep as string
        return value;
    }
  }
}
