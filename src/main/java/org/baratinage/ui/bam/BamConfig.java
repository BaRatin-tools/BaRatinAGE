package org.baratinage.ui.bam;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.baratinage.jbam.AbstractParameter;
import org.baratinage.jbam.Distribution;
import org.baratinage.jbam.DistributionType;
import org.baratinage.jbam.Parameter;
import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.PredictionInput;
import org.baratinage.jbam.PredictionOutput;
import org.baratinage.jbam.PredictionState;
import org.baratinage.jbam.VariableParameter;
import org.baratinage.utils.ConsoleLogger;
import org.json.JSONArray;
import org.json.JSONObject;

/*
## High Priority

1. **Constructors mutate the caller's JSON**
   - `BamConfig(JSONObject, ...)` writes `_version` (including the `-1` legacy sentinel) and `_bamItemType` back into the passed object.
   - Because `getChild` wraps the *live* nested JSON, loading a config pollutes it with `"_version": -1`, which gets persisted on the next save and blurs the "legacy config" check (`VERSION == -1`).
   - Fix: only read `_version` when present, don't rewrite it; only inject metadata for newly constructed configs.

ME: I think we should simply drop "VERSION"... This class should simply combine FILE_PATHS and JSON in a smart way.

2. **`getChild` `FILE_PATHS` handling is asymmetric and effectively a no-op**
   - The child receives a *copy* of the parent's list, so paths added by a child during load never reach the parent (opposite of `setChild`).
   - The child sees all sibling files, not only its own.
   - At load time the list is always empty anyway (`BamProjectLoader` passes no paths; files are unzipped flat into the temp dir).
   - Fix: pick one model — either share the same `List` instance (private non-copying constructor), or pass an empty list and drop the `(JSONObject, List<String>)` overload. Also remove the `List → String[]` varargs round-trip.

ME: yeah, all this should be private and nesting should be kept with accessors flattening the the files.

3. **`RatingCurve.save` drops files from `hydrauConfig` and `structError`**
   - It still uses raw `JSON.put(... .JSON)` instead of `setChild(...)`.
   - `FILE_PATHS` from `hydrauConfParent.saveConfig()` / `structErrorParent.saveConfig()` (e.g. QFH prior-rating-curve files, backups) are therefore never zipped into the project.
   - Fix: use `setChild` uniformly for all child configs (`hydrauConfig`, `gaugings`, `structError`, `bamExeController`).

ME: irrelevant I think because files are saved from the component them selve (because they are part of the project)

4. **`getChild` silently masks missing/non-object keys**
   - `optJSONObject(key, new JSONObject())` turns absent or corrupt entries into an empty config.
   - Prefer returning `null` (or logging) so callers like `RatingCurve.load` can handle legacy/missing keys explicitly.

ME: I've added a warning

## Lower Priority / Style

5. **Null handling in varargs constructor** — `new BamConfig(null)` or `new BamConfig(json, (String[]) null)` throws NPE; add guards.
6. **`BamExecutionController.toJSON()` zips unconditionally** — `RatingCurve.save(false)` still performs I/O and touches temp files; pass `writeFiles` through or document the behavior.
7. **Legacy fallback duplication** — the `if (json.has(...)) getChild(...) else fromJSON(fullJson)` pattern would be simpler with a null-returning `getChild`.

## Pre-Existing Bugs Noted (not introduced by this change)

- `BamConfig.getConfig(PredictionInput)` builds `jsonData` from `dataColumns` but never puts it into the output JSON; `toJSONArray` overloads NPE on `null` inputs.
- `BaratinageV2Importer.addRatingCurve` calls `bamItem.load(new BamConfig(json))` twice.

====

## On dropping `VERSION` — I agree

Where `_version` is actually consumed today:
- `HydraulicConfiguration.load` and `HydraulicConfigurationBAC.load`: `if (config.VERSION == -1)` to detect old flat-layout configs and migrate to the new nested shape.
- `BamItemParent.fromJSON`: `if (bamItemBackup.VERSION < 0 && backupJson.has("jsonObject"))` for a double-wrapped legacy backup.
- Every other item writes `_version: 0` and never reads it. `BamProjectSaver` already writes `fileVersion: 0` in `main_config.json`, which `BamProjectLoader` never reads either.

So yes, the version is payload noise at the cheapest and a half-implemented migration hook at best. A schema version is a property of the *file/project*, not of every nested child object — a `_version` sitting next to `bamExeController` or `configSnapshot` has no sensible migration semantics, and nested children would each carry their own meaningless number.

### Proposed placement

- `BamProjectLoader` reads `fileVersion` from `main_config.json` (missing → legacy v0).
- A dedicated `BamProjectConfig` / migrator owns the `(fileVersion, itemType, JSONObject) → migrated JSONObject` transforms before `item.load(config)`. The item classes then become version-agnostic; their legacy branches (`VERSION == -1`, `has("jsonObject")`) move into the migrator, where the old layout is known.
- Items only ever parse the current schema.

### Caveats

- If item configs ever become independently importable/exportable (not just via project file / clone / V2 importer), a version per item config is still useful — but it should be read by the loader/migrator, not by `BamItem.load`.
- Migration by structure (presence of old keys) works while there are only ~2 legacy shapes, but a single explicit `fileVersion` is cleaner once formats start evolving.

Bonus: dropping `VERSION` also removes half of the constructor-mutation issue. `_bamItemType` / `TYPE` looks write-only too (no external reader found) — if that's not planned for generic deserialization, drop it as well and the `JSONObject` constructor becomes a pure read, no mutation.

## On your other notes

1. **Drop `VERSION`** — agreed, see above.
2. **Private constants + flattening accessors** — good; a single flattened `FILE_PATHS` view (or one shared list owned by the root config) removes the copy asymmetry cleanly. Note load-time paths are empty anyway, so flattening mainly matters for save.
3. **"Files saved from components themselves"** — mostly fair, but verify: `HydraulicConfigurationQFH.save` populates `FILE_PATHS` (prior rating curve), and `BamItemParent.saveConfig` adds `bamItemBackup.FILE_PATHS`. If `RatingCurve.save` keeps raw `JSON.put` for those two children, those paths never reach `BamProjectSaver`'s zip. If they're always regenerated on load, fine; otherwise route them through `setChild`.
4. **Warning added** — good. Also warn when the key exists but isn't a JSON object, otherwise that case stays silent.


*/

public class BamConfig {
  public final BamItemType TYPE;
  public final int VERSION;
  public final List<String> FILE_PATHS;
  public final JSONObject JSON;

  public BamConfig(JSONObject config, List<String> filePaths) {
    this(config, filePaths.toArray(new String[filePaths.size()]));
  }

  public BamConfig(JSONObject config, String... filePaths) {
    FILE_PATHS = new ArrayList<>();
    for (String fp : filePaths) {
      FILE_PATHS.add(fp);
    }
    JSON = config;
    int version = -1;
    if (config.has("_version")) {
      version = config.getInt("_version");
    }
    VERSION = version;
    JSON.put("_version", VERSION);
    BamItemType type = null;
    if (config.has("_bamItemType")) {
      type = BamItemType.getBamItemType(config.getString("_bamItemType"));
    }
    TYPE = type;
    if (type != null) {
      JSON.put("_bamItemType", TYPE.id);
    }
  }

  public BamConfig(int version) {
    this(version, null);
  }

  public BamConfig(int version, BamItemType type) {
    FILE_PATHS = new ArrayList<>();
    JSON = new JSONObject();
    VERSION = version;
    JSON.put("_version", VERSION);
    TYPE = type;
    if (TYPE != null) {
      JSON.put("_bamItemType", TYPE.id);
    }
  }

  public void setChild(String key, BamConfig otherConfig) {
    JSON.put(key, otherConfig.JSON);
    FILE_PATHS.addAll(otherConfig.FILE_PATHS);
  }

  public BamConfig getChild(String key) {
    if (!JSON.has(key)) {
      ConsoleLogger.warn("Missing key '%s'".formatted(key));
    }
    JSONObject obj = JSON.optJSONObject(key, new JSONObject());
    return new BamConfig(obj, FILE_PATHS);
  }

  private static <A> JSONArray toJSONArray(A[] objects, Function<A, JSONObject> transformer) {
    JSONArray jsonArray = new JSONArray();
    for (A o : objects) {
      jsonArray.put(transformer.apply(o));
    }
    return jsonArray;
  }

  private static JSONArray toJSONArray(String[] strs) {
    JSONArray jsonArray = new JSONArray();
    if (strs != null) {
      for (String s : strs) {
        jsonArray.put(s);
      }
    }
    return jsonArray;
  }

  private static JSONArray toJSONArray(double[] doubles) {
    if (doubles == null) {
      return null;
    }
    JSONArray jsonArray = new JSONArray();
    for (Double d : doubles) {
      jsonArray.put(d);
    }
    return jsonArray;
  }

  public static JSONObject getConfig(IModelDefinition modelDefinition) {
    JSONObject json = new JSONObject();
    json.put("modelId", modelDefinition.getModelId());
    json.put("inputNames", toJSONArray(modelDefinition.getInputNames()));
    json.put("outputNames", toJSONArray(modelDefinition.getOutputNames()));
    json.put("nParameters", modelDefinition.getNumberOfParameters());
    json.put("xTra", modelDefinition.getXtra(""));
    return json;
  }

  public static JSONObject getConfig(IPriors priors) {
    JSONArray jsonParameterArray = new JSONArray();
    AbstractParameter[] parameters = priors.getParameters();
    if (parameters != null) {
      for (AbstractParameter p : parameters) {
        if (p != null) {
          jsonParameterArray.put(getConfig(p));
        }
      }
    }
    JSONObject json = new JSONObject();
    json.put("parameters", jsonParameterArray);
    return json;
  }

  private static JSONObject getConfig(AbstractParameter parameter) {
    JSONObject json = new JSONObject();
    json.put("name", parameter.name);
    json.put("initalGuess", parameter.initialGuess); // FIXME: typo in key
    switch (parameter) {
      case Parameter p:
        json.put("isVariable", false);
        json.put("distribution", getConfig(p.distribution));
        break;
      case VariableParameter vp:
        json.put("isVariable", true);
        json.put("periodSetId", vp.periodSetId);
        JSONArray jsonSubPar = new JSONArray();
        for (int k = 0; k < vp.subParameters.size(); k++) {
          jsonSubPar.put(getConfig(vp.subParameters.get(k)));
        }
        json.put("subParameters", jsonSubPar);
        break;
    }

    return json;
  }

  private static JSONObject getConfig(Distribution distribution) {
    JSONObject json = new JSONObject();
    json.put("distributionType", getConfig(distribution.type));
    json.put("parameterValues", toJSONArray(distribution.parameterValues));
    return json;
  }

  private static JSONObject getConfig(DistributionType distributionType) {
    JSONObject json = new JSONObject();
    json.put("bamName", distributionType.bamName);
    json.put("parameterNames", toJSONArray(distributionType.parameterNames));
    return json;
  }

  public static JSONObject getConfig(IPredictionMaster predictionMaster) {
    JSONObject json = new JSONObject();
    PredExpSet predExpSet = predictionMaster.getPredExps();
    if (predExpSet != null) {
      json.put("predExpSet", toJSONArray(predExpSet.predExperiments, BamConfig::getConfig));
    }
    return json;
  }

  private static JSONObject getConfig(PredExp predExp) {
    return getConfig(predExp.predConfig);
  }

  private static JSONObject getConfig(PredictionConfig predictionConfig) {
    JSONObject json = new JSONObject();
    json.put("spagFileName", predictionConfig.predictionConfigFileName);
    json.put("inputs", toJSONArray(predictionConfig.inputs, BamConfig::getConfig));
    json.put("outputs", toJSONArray(predictionConfig.outputs, BamConfig::getConfig));
    json.put("states", toJSONArray(predictionConfig.states, BamConfig::getConfig));
    json.put("propagateParametricUncertainty", predictionConfig.propagateParametricUncertainty);
    json.put("printProgress", predictionConfig.printProgress);
    json.put("nPriorReplicates", predictionConfig.nPriorReplicates);
    return json;
  }

  private static JSONObject getConfig(PredictionState state) {
    JSONObject json = new JSONObject();
    json.put("spagFileName", state.spagFileName);
    json.put("envFileName", state.envFileName);
    json.put("structuralError", state.structuralError);
    json.put("transpose", state.transpose);
    json.put("createEnvelop", state.createEnvelop);
    return json;
  }

  private static JSONObject getConfig(PredictionOutput output) {
    JSONObject json = new JSONObject();
    json.put("spagFileName", output.spagFileName);
    json.put("envFileName", output.envFileName);
    json.put("structuralError", output.structuralError);
    json.put("transpose", output.transpose);
    json.put("createEnvelop", output.createEnvelop);
    return json;
  }

  private static JSONObject getConfig(PredictionInput input) {
    JSONArray jsonData = new JSONArray();
    for (double[] column : input.dataColumns) {
      jsonData.put(toJSONArray(column));
    }
    JSONObject json = new JSONObject();
    json.put("fileName", input.fileName);
    json.put("nObs", input.nObs);
    json.put("nSpag", input.nSpag);
    json.put("jsonData", jsonData);
    return json;
  }
}
