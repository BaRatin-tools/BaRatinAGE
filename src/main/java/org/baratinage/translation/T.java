package org.baratinage.translation;

import java.lang.ref.WeakReference;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import javax.swing.AbstractButton;
import javax.swing.JLabel;
import org.baratinage.AppSetup;
import org.baratinage.ui.config.ConfigItem;
import org.baratinage.utils.ConsoleLogger;

public class T {

  private static class TranslatableList extends ArrayList<Translatable> {}

  private static Map<Object, TranslatableList> translatables;
  private static TResources resources;
  private static Locale currentLocale;
  private static final String NO_OWNER = "NO_OWNER";

  public static void init() {
    resources = new TResources();

    translatables = new WeakHashMap<>();
    hierarchy = new WeakHashMap<>();

    setLocale();
  }

  public static void reset() {
    translatables.clear();
  }

  public static void reloadResources() {
    resources = new TResources();
    updateTranslations();
  }

  public static void setLocale() {
    String prefKey = AppSetup.CONFIG.LANGUAGE_KEY.get();
    if (!prefKey.equals("")) {
      setLocale(prefKey);
      return;
    }
    currentLocale = Locale.getDefault();
  }

  public static void setLocale(String localeKey) {
    setLocale(Locale.forLanguageTag(localeKey));
  }

  public static void setLocale(Locale locale) {
    currentLocale = locale;
    Locale.setDefault(locale);
    AppSetup.CONFIG.LANGUAGE_KEY.set(locale.getLanguage(), ConfigItem.SCOPE.GLOBAL);
    AppSetup.CONFIG.saveConfig();
    updateTranslations();
  }

  public static Locale getLocale() {
    return currentLocale;
  }

  public static String getLocaleKey() {
    return currentLocale.getLanguage();
  }

  public static String text(String itemKey) {
    return resources.getTranslation(currentLocale.getLanguage(), itemKey);
  }

  public static String text(String itemKey, Object... args) {
    String rawText = text(itemKey);
    // escaping single quotes, see: https://stackoverflow.com/q/17544794
    rawText = rawText.replaceAll("(?<!')'(?!')", "''");
    MessageFormat msgFormat = new MessageFormat(rawText);
    msgFormat.setLocale(currentLocale);
    String formattedText = msgFormat.format(args);
    return formattedText;
  }

  public static String html(String itemKey) {
    return html(itemKey, new Object[0]);
  }

  public static String html(String itemKey, Object... args) {
    return "<html>" + text(itemKey, args) + "</html>";
  }

  public static Locale[] getAvailableLocales() {
    return resources.getAllLocales();
  }

  public static String getLocaleLabelString(Locale l) {
    String key = l.getLanguage();
    String name = l.getDisplayName(l);
    String nameInCurrentLocal = l.getDisplayName(getLocale());
    return String.format("(%s) %s - %s", key, nameInCurrentLocal, name);
  }

  public static void permanent(Translatable translatable) {
    t(NO_OWNER, translatable);
  }

  public static void t(Object owner, Translatable translatable) {
    TranslatableList trList = new TranslatableList();
    if (translatables.containsKey(owner)) {
      trList = translatables.get(owner);
    }
    trList.add(translatable);
    translatables.put(owner, trList);
    translatable.translate();
  }

  public static void t(Object owner, JLabel label, boolean useHtml, String key, Object... args) {
    t(
        owner,
        () -> {
          label.setText(useHtml ? html(key, args) : text(key, args));
        });
  }

  public static void t(
      Object owner, AbstractButton button, boolean useHtml, String key, Object... args) {
    t(
        owner,
        () -> {
          button.setText(useHtml ? html(key, args) : text(key, args));
        });
  }

  public static void updateTranslation(Object owner) {
    if (translatables.containsKey(owner)) {
      TranslatableList list = translatables.get(owner);
      for (Translatable tr : list) {
        tr.translate();
      }
    }
  }

  public static void updateTranslations() {
    for (Object object : translatables.keySet()) {
      TranslatableList list = translatables.get(object);
      if (list == null) {
        // Note: I've had some issue if Object is an array list that
        // is emptied with clear() after having elements added to it....
        ConsoleLogger.error(
            "translatables list is null for the following object > "
                + object
                + " ("
                + object.getClass()
                + ")");
        continue;
      }
      for (Translatable tr : list) {
        tr.translate();
      }
    }
  }

  public static void printStats(boolean printList) {
    printTranslatableStats(printList);
    printHierachyStats(printList);
  }

  public static void printTranslatableStats(boolean printList) {
    int nChildren = 0;
    for (Object o : translatables.keySet()) {
      nChildren += translatables.get(o).size();
    }
    ConsoleLogger.log(
        "There are " + translatables.size() + " translatables owners (" + nChildren + ").");
    if (printList) {
      for (Object o : translatables.keySet()) {
        String oStr = o.toString();
        oStr = oStr.substring(0, Math.min(oStr.length(), 70));
        int n = translatables.get(o).size();
        ConsoleLogger.log("> " + oStr + "  >  " + n + " translatable(s).");
      }
    }
  }

  public static void printHierachyStats(boolean printList) {
    int nChildren = 0;
    for (Object o : hierarchy.keySet()) {
      nChildren += hierarchy.get(o).size();
    }
    ConsoleLogger.log(
        "There are "
            + hierarchy.size()
            + " translatable owners with children owners ("
            + nChildren
            + ").");
    if (printList) {
      for (Object o : hierarchy.keySet()) {
        String oStr = o.toString();
        oStr = oStr.substring(0, Math.min(oStr.length(), 70));
        int n = hierarchy.get(o).size();
        ConsoleLogger.log("> " + oStr + "  >  " + (n < 2 ? n + " child." : n + " children."));
      }
    }
  }

  private static Map<Object, List<WeakReference<Object>>> hierarchy;

  public static void updateHierarchy(Object parent, Object child) {
    List<WeakReference<Object>> children =
        hierarchy.containsKey(parent) ? hierarchy.get(parent) : new ArrayList<>();
    children.add(new WeakReference<Object>(child));
    hierarchy.put(parent, children);
  }

  // FIXME: there should be two distinct method
  // - removeChildren() which remove children
  // - removeOwnerAndChildren() which remove both children and owner
  public static void clear(Object owner) {
    try {
      clearOwnerRecursively(owner);
      // remove owners from children list of other owners
      clearOwnerFromOthersChildrenList(owner);
    } catch (Exception e) {
      ConsoleLogger.error("Clearing owner '%s' failed !".formatted(owner.toString()));
      ConsoleLogger.error(e);
    }
  }

  private static void clearOwnerRecursively(Object owner) {
    // remove owner and all its children (recursively)
    if (hierarchy.containsKey(owner)) {
      List<WeakReference<Object>> children = hierarchy.get(owner);
      for (WeakReference<Object> childRef : children) {
        Object child = childRef.get();
        if (child != null) {
          clearOwnerRecursively(child);
        }
      }
      hierarchy.remove(owner);
    }
    // remove translatables associated with the owner
    if (translatables.containsKey(owner)) {
      translatables.remove(owner);
    }
  }

  private static void clearOwnerFromOthersChildrenList(Object owner) {
    // Take a snapshot because WeakHashMap keys may disappear during iteration
    List<Object> keysSnapshot = new ArrayList<>(hierarchy.keySet());
    for (Object o : keysSnapshot) {
      List<WeakReference<Object>> children = hierarchy.get(o);
      if (children == null) continue;
      children.removeIf(weakRef -> {
        Object wro = weakRef.get();
        return wro != null && wro.equals(owner);
      });
    }
  }
}
