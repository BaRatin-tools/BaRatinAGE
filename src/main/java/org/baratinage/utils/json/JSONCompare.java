package org.baratinage.utils.json;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.baratinage.utils.ConsoleLogger;
import org.json.JSONArray;
import org.json.JSONObject;

public class JSONCompare {

  public record Entry(String path, String kind, Object left, Object right) {}

  public record Result(List<Entry> entries) {
    public Result {
      entries = List.copyOf(entries);
    }

    public boolean matching() {
      return entries.isEmpty();
    }
  }

  private static final Comparator<String> CHILD_KEY_ORDER =
    JSONCompare::compareKeys;

  public static Result compare(JSONObject a, JSONObject b) {
    List<Entry> entries = new ArrayList<>();
    compareObjects(a, b, "", entries);
    return new Result(entries);
  }

  public static Result compare(JSONArray a, JSONArray b) {
    List<Entry> entries = new ArrayList<>();
    compareArrays(a, b, "", entries);
    return new Result(entries);
  }

  private static void compareObjects(
    JSONObject a,
    JSONObject b,
    String path,
    List<Entry> entries
  ) {
    Set<String> keys = new HashSet<>();
    keys.addAll(a.keySet());
    keys.addAll(b.keySet());

    List<String> sortedKeys = new ArrayList<>(keys);
    sortedKeys.sort(CHILD_KEY_ORDER);

    for (String key : sortedKeys) {
      String childPath = joinPath(path, key);

      if (!a.has(key) || !b.has(key)) {
        entries.add(
          new Entry(
            childPath,
            "missing",
            normalizeValue(a.has(key) ? a.opt(key) : null),
            normalizeValue(b.has(key) ? b.opt(key) : null)
          )
        );
        continue;
      }

      boolean aNull = a.isNull(key);
      boolean bNull = b.isNull(key);
      if (aNull != bNull) {
        entries.add(
          new Entry(
            childPath,
            "null",
            normalizeValue(a.opt(key)),
            normalizeValue(b.opt(key))
          )
        );
        continue;
      }
      if (aNull) {
        continue;
      }

      compareValues(a.opt(key), b.opt(key), childPath, entries);
    }
  }

  private static void compareArrays(
    JSONArray a,
    JSONArray b,
    String path,
    List<Entry> entries
  ) {
    int n = a.length();
    int m = b.length();
    if (n != m) {
      entries.add(
        new Entry(path, "length", normalizeValue(a), normalizeValue(b))
      );
      return;
    }

    for (int k = 0; k < n; k++) {
      String childPath = path + "[" + k + "]";

      boolean aNull = a.isNull(k);
      boolean bNull = b.isNull(k);
      if (aNull != bNull) {
        entries.add(
          new Entry(
            childPath,
            "null",
            normalizeValue(a.opt(k)),
            normalizeValue(b.opt(k))
          )
        );
        continue;
      }
      if (aNull) {
        continue;
      }

      compareValues(a.opt(k), b.opt(k), childPath, entries);
    }
  }

  private static void compareValues(
    Object a,
    Object b,
    String path,
    List<Entry> entries
  ) {
    // JSONObject
    if (a instanceof JSONObject) {
      if (!(b instanceof JSONObject)) {
        entries.add(
          new Entry(path, "type", normalizeValue(a), normalizeValue(b))
        );
        return;
      }
      compareObjects((JSONObject) a, (JSONObject) b, path, entries);

      // JSONArray
    } else if (a instanceof JSONArray) {
      if (!(b instanceof JSONArray)) {
        entries.add(
          new Entry(path, "type", normalizeValue(a), normalizeValue(b))
        );
        return;
      }
      compareArrays((JSONArray) a, (JSONArray) b, path, entries);

      // String
    } else if (a instanceof String) {
      if (!(b instanceof String)) {
        entries.add(
          new Entry(path, "type", normalizeValue(a), normalizeValue(b))
        );
        return;
      }
      if (!((String) a).equals((String) b)) {
        entries.add(
          new Entry(path, "string", normalizeValue(a), normalizeValue(b))
        );
      }

      // Double or Integer
    } else if (a instanceof Number) {
      if (!(b instanceof Number)) {
        entries.add(
          new Entry(path, "type", normalizeValue(a), normalizeValue(b))
        );
        return;
      }
      double aDouble = ((Number) a).doubleValue();
      double bDouble = ((Number) b).doubleValue();
      if (!nearlyEqual(aDouble, bDouble)) {
        entries.add(
          new Entry(path, "number", normalizeValue(a), normalizeValue(b))
        );
      }
    } else if (a instanceof Boolean) {
      if (!(b instanceof Boolean)) {
        entries.add(
          new Entry(path, "type", normalizeValue(a), normalizeValue(b))
        );
        return;
      }
      if (!((Boolean) a).equals((Boolean) b)) {
        entries.add(
          new Entry(path, "boolean", normalizeValue(a), normalizeValue(b))
        );
      }
    } else {
      ConsoleLogger.error("unhandle comparison case! Should not happend!");
      if (!a.toString().equals(b.toString())) {
        entries.add(
          new Entry(path, "unknown", normalizeValue(a), normalizeValue(b))
        );
      }
    }
  }

  private static String joinPath(String path, String key) {
    return path.isEmpty() ? key : path + "." + key;
  }

  private static Object normalizeValue(Object value) {
    if (value == null || value == JSONObject.NULL) {
      return null;
    }
    return value;
  }

  private static int compareKeys(String a, String b) {
    try {
      return Integer.compare(Integer.parseInt(a), Integer.parseInt(b));
    } catch (NumberFormatException e) {
      return a.compareTo(b);
    }
  }

  public static boolean nearlyEqual(double a, double b) {
    return nearlyEqual(a, b, 1e-4);
  }

  public static boolean nearlyEqual(double a, double b, double epsilon) {
    return Math.abs(a - b) <= epsilon;
  }
}
