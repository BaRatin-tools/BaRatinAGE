package org.baratinage.ui.bam.sync;

import org.json.JSONObject;

public record ConfigField(String key, ConfigCategory category, String subject, Object value) {
  public static Object canonicalNumber(double value) {
    if (Double.isNaN(value)) {
      return "NaN";
    }
    if (Double.isInfinite(value)) {
      return value > 0 ? "Infinity" : "-Infinity";
    }
    return value == 0.0 ? 0.0 : value;
  }

  public static Object canonicalValue(Object value) {
    if (value == null || value == JSONObject.NULL) {
      return null;
    }
    if (value instanceof Number number) {
      return canonicalNumber(number.doubleValue());
    }
    return value;
  }
}
