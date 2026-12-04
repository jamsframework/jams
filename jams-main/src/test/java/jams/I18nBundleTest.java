/*
 * I18nBundleTest.java
 *
 * This file is part of JAMS
 * Copyright (C) FSU Jena
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public License
 * as published by the Free Software Foundation; either version 3
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, see <http://www.gnu.org/licenses/>.
 *
 */
package jams;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Checks the language files of JAMS (JAMSBundle) and of the model
 * documentation (DOKUBundle): English and German must have the same keys, no
 * key may be defined twice, and every key that the Java sources of the JAMS
 * modules ask for, with JAMS.i18n("...") or Bundle.resources.getString("..."),
 * must exist. Keys that are put together at runtime from text and data, e.g.
 * JAMS.i18n("Unknown unit " + unit), are reported as well: such keys can never
 * be in a language file, use MessageFormat with a {0} placeholder instead.
 */
public class I18nBundleTest {

    /**
     * A language file and the call that reads from it in the sources.
     */
    private static final class Bundle {

        final Path dir;
        final String name;
        final Pattern call;

        Bundle(Path dir, String name, String callPrefix) {
            this.dir = dir;
            this.name = name;
            // the call followed by one or more string literals joined with +
            this.call = Pattern.compile(callPrefix
                    + "\\(\\s*(\"(?:[^\"\\\\]|\\\\.)*\"(?:\\s*\\+\\s*\"(?:[^\"\\\\]|\\\\.)*\")*)\\s*([)+])");
        }

        Path en() {
            return dir.resolve(name + ".properties");
        }

        Path de() {
            return dir.resolve(name + "_de.properties");
        }
    }

    private static final Bundle[] BUNDLES = {
        new Bundle(Paths.get("src/main/java/resources/i18n"), "JAMSBundle", "JAMS\\.i18n"),
        new Bundle(Paths.get("../jams-ui/src/main/java/resources/doc/i18n"), "DOKUBundle", "Bundle\\.resources\\.getString")};
    private static final Pattern LITERAL = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"");

    /**
     * Reads a properties file line by line, so that keys defined twice are
     * seen. Values are not needed.
     */
    private static Map<String, Integer> readKeys(Path file, List<String> duplicates) throws IOException {
        Map<String, Integer> keys = new LinkedHashMap<>();
        List<String> lines = Files.readAllLines(file, StandardCharsets.ISO_8859_1);
        StringBuilder logical = new StringBuilder();
        int start = 0;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (logical.length() == 0) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#") || t.startsWith("!")) {
                    continue;
                }
                start = i + 1;
            }
            logical.append(line).append('\n');
            // a line ending with an odd number of backslashes continues
            int bs = 0;
            for (int j = line.length() - 1; j >= 0 && line.charAt(j) == '\\'; j--) {
                bs++;
            }
            if (bs % 2 == 1) {
                continue;
            }
            Properties p = new Properties();
            p.load(new StringReader(logical.toString()));
            for (String key : p.stringPropertyNames()) {
                if (keys.containsKey(key)) {
                    duplicates.add(file.getFileName() + ":" + start + " \"" + key + "\" (first in line " + keys.get(key) + ")");
                } else {
                    keys.put(key, start);
                }
            }
            logical.setLength(0);
        }
        return keys;
    }

    private static String unescape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\' || i + 1 >= s.length()) {
                b.append(c);
                continue;
            }
            char n = s.charAt(++i);
            switch (n) {
                case 'n':
                    b.append('\n');
                    break;
                case 't':
                    b.append('\t');
                    break;
                case 'r':
                    b.append('\r');
                    break;
                case 'u':
                    b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                    i += 4;
                    break;
                default:
                    b.append(n);
            }
        }
        return b.toString();
    }

    /**
     * The source directories of all modules of the JAMS build.
     */
    private static List<Path> sourceDirs() throws IOException {
        Path root = Paths.get("").toAbsolutePath().getParent();
        String pom = new String(Files.readAllBytes(root.resolve("pom.xml")), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("<module>([^<]+)</module>").matcher(pom);
        List<Path> dirs = new ArrayList<>();
        while (m.find()) {
            Path dir = root.resolve(m.group(1).trim()).resolve("src/main/java");
            if (Files.isDirectory(dir)) {
                dirs.add(dir);
            }
        }
        return dirs;
    }

    @Test
    public void englishAndGermanHaveTheSameKeys() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Bundle b : BUNDLES) {
            List<String> duplicates = new ArrayList<>();
            Set<String> en = readKeys(b.en(), duplicates).keySet();
            Set<String> de = readKeys(b.de(), duplicates).keySet();
            for (String d : duplicates) {
                problems.add("defined twice: " + d);
            }
            for (String k : new TreeSet<>(en)) {
                if (!de.contains(k)) {
                    problems.add("missing in " + b.de().getFileName() + ": " + k);
                }
            }
            for (String k : new TreeSet<>(de)) {
                if (!en.contains(k)) {
                    problems.add("missing in " + b.en().getFileName() + ": " + k);
                }
            }
        }
        assertTrue(problems.isEmpty(), "Language files differ:\n  " + String.join("\n  ", problems));
    }

    @Test
    public void allKeysUsedInTheSourcesExist() throws IOException {
        Set<String> missing = new TreeSet<>();
        Set<String> composed = new TreeSet<>();
        for (Bundle b : BUNDLES) {
            Set<String> en = readKeys(b.en(), new ArrayList<>()).keySet();
            checkSources(b, en, missing, composed);
        }
        assertTrue(missing.isEmpty(), "Keys used in the sources but missing in the language file:\n  "
                + String.join("\n  ", missing));
        assertTrue(composed.isEmpty(), "Keys composed from text and data (use MessageFormat with {0}):\n  "
                + String.join("\n  ", composed));
    }

    private static void checkSources(Bundle b, Set<String> en, Set<String> missing, Set<String> composed)
            throws IOException {
        for (Path dir : sourceDirs()) {
            List<Path> files;
            try (Stream<Path> s = Files.walk(dir)) {
                files = s.filter(f -> f.toString().endsWith(".java")).sorted().toList();
            }
            for (Path f : files) {
                // commented out code is blanked, line numbers stay the same
                StringBuilder code = new StringBuilder();
                boolean inComment = false;
                for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                    String t = line.trim();
                    boolean skip = inComment || t.startsWith("/*") || t.startsWith("//") || t.startsWith("*");
                    if (inComment || t.startsWith("/*")) {
                        inComment = !t.contains("*/");
                    }
                    code.append(skip ? "" : line).append('\n');
                }
                Matcher m = b.call.matcher(code);
                while (m.find()) {
                    StringBuilder key = new StringBuilder();
                    Matcher lit = LITERAL.matcher(m.group(1));
                    while (lit.find()) {
                        key.append(unescape(lit.group(1)));
                    }
                    int line = 1;
                    for (int k = 0; k < m.start(); k++) {
                        if (code.charAt(k) == '\n') {
                            line++;
                        }
                    }
                    String where = "   (" + dir.getParent().getParent().getParent().getFileName() + "/" + dir.relativize(f) + ":" + line + ")";
                    if (m.group(2).equals("+")) {
                        composed.add(b.name + ": " + key + "..." + where);
                    } else if (!en.contains(key.toString())) {
                        missing.add(b.name + ": " + key + where);
                    }
                }
            }
        }
    }
}
