package org.baratinage.ui.component;

import java.awt.Dimension;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.UIManager;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.baratinage.utils.ConsoleLogger;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Fills the shortcuts panel FlatLaf adds to the left of any JFileChooser with the user's own
 * folders on Linux: home, standard folders (desktop, documents, downloads), and the bookmarks of
 * the GTK (GNOME, Xfce, Cinnamon...) and KDE file managers. On other systems, nothing is changed.
 */
public class FileChooserShortcuts {

  private static final Pattern XDG_USER_DIR =
      Pattern.compile("^\\s*XDG_(DESKTOP|DOCUMENTS|DOWNLOAD)_DIR=\"(.*)\"\\s*$");

  public static void init() {
    if (!System.getProperty("os.name").toLowerCase().startsWith("linux")) {
      return;
    }
    Map<File, String> shortcuts = new LinkedHashMap<>();
    Function<File[], File[]> filesFunction =
        defaultFiles -> {
          shortcuts.clear();
          shortcuts.putAll(getShortcuts());
          return shortcuts.isEmpty() ? defaultFiles : shortcuts.keySet().toArray(new File[0]);
        };
    // when null is returned, FlatLaf uses the default name
    Function<File, String> displayNameFunction = shortcuts::get;

    UIManager.put("FileChooser.shortcuts.filesFunction", filesFunction);
    UIManager.put("FileChooser.shortcuts.displayNameFunction", displayNameFunction);
    UIManager.put("FileChooser.shortcuts.buttonSize", new Dimension(136, 52));
    UIManager.put("FileChooser.shortcuts.iconSize", new Dimension(24, 24));
  }

  /** Existing folders and the names to display, in display order and without duplicates. */
  private static Map<File, String> getShortcuts() {
    Path home = Path.of(System.getProperty("user.home"));
    Path config = getXdgDir("XDG_CONFIG_HOME", home.resolve(".config"));
    Path data = getXdgDir("XDG_DATA_HOME", home.resolve(".local/share"));

    Map<File, String> shortcuts = new LinkedHashMap<>();
    addShortcut(shortcuts, home, null);
    // an unreadable or malformed file must never prevent the file chooser from opening
    tryReading(config.resolve("user-dirs.dirs"), f -> addXdgUserDirs(shortcuts, f, home));
    tryReading(config.resolve("gtk-3.0/bookmarks"), f -> addGtkBookmarks(shortcuts, f));
    tryReading(data.resolve("user-places.xbel"), f -> addKdePlaces(shortcuts, f));
    return shortcuts;
  }

  private static Path getXdgDir(String variable, Path defaultDir) {
    String value = System.getenv(variable);
    return value == null || value.isBlank() ? defaultDir : Path.of(value);
  }

  private interface FileParser {
    void parse(Path file) throws Exception;
  }

  private static void tryReading(Path file, FileParser parser) {
    if (!Files.isRegularFile(file)) {
      return;
    }
    try {
      parser.parse(file);
    } catch (Exception e) {
      ConsoleLogger.error(e);
    }
  }

  // example of line: XDG_DOCUMENTS_DIR="$HOME/Documents"
  private static void addXdgUserDirs(Map<File, String> shortcuts, Path file, Path home)
      throws IOException {
    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
      Matcher matcher = XDG_USER_DIR.matcher(line);
      if (matcher.matches()) {
        addShortcut(shortcuts, Path.of(matcher.group(2).replace("$HOME", home.toString())), null);
      }
    }
  }

  // example of line: file:///data/my%20stations Optional label
  private static void addGtkBookmarks(Map<File, String> shortcuts, Path file) throws IOException {
    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
      String[] uriAndLabel = line.strip().split(" ", 2);
      addShortcut(shortcuts, uriAndLabel[0], uriAndLabel.length == 2 ? uriAndLabel[1] : null);
    }
  }

  private static void addKdePlaces(Map<File, String> shortcuts, Path file) throws Exception {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newDefaultInstance();
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    NodeList bookmarks =
        factory.newDocumentBuilder().parse(file.toFile()).getElementsByTagName("bookmark");
    for (int i = 0; i < bookmarks.getLength(); i++) {
      Element bookmark = (Element) bookmarks.item(i);
      if (!"true".equals(getText(bookmark, "IsHidden"))) {
        addShortcut(shortcuts, bookmark.getAttribute("href"), getText(bookmark, "title"));
      }
    }
  }

  private static String getText(Element element, String tagName) {
    NodeList nodes = element.getElementsByTagName(tagName);
    return nodes.getLength() == 0 ? null : nodes.item(0).getTextContent().strip();
  }

  private static void addShortcut(Map<File, String> shortcuts, String uri, String name) {
    // Java can only browse local folders: remote ones (sftp://, smb://, ...) are ignored
    if (!uri.startsWith("file:///")) {
      return;
    }
    try {
      addShortcut(shortcuts, Path.of(URI.create(uri)), name);
    } catch (IllegalArgumentException e) {
      ConsoleLogger.error(e);
    }
  }

  private static void addShortcut(Map<File, String> shortcuts, Path path, String name) {
    File dir = path.normalize().toFile();
    if (dir.isDirectory()) {
      String defaultName = dir.getName().isEmpty() ? dir.getPath() : dir.getName();
      shortcuts.putIfAbsent(dir, name == null || name.isBlank() ? defaultName : name);
    }
  }
}
