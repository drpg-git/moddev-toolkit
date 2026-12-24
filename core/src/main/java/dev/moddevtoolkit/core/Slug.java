package dev.moddevtoolkit.core;

import java.util.Locale;

/** Turns whatever the tester typed as a tag into a stable folder name. */
public final class Slug {
    public static final String INBOX = "inbox";
    private static final int MAX = 48;
    private static final String CYR = "абвгдеёжзийклмнопрстуфхцчшщъыьэюяіїєґ";
    private static final String[] LAT = {
        "a", "b", "v", "g", "d", "e", "e", "zh", "z", "i", "y", "k", "l", "m", "n", "o", "p", "r", "s", "t", "u",
        "f", "kh", "ts", "ch", "sh", "sch", "", "y", "", "e", "yu", "ya", "i", "yi", "ye", "g"
    };

    private Slug() {}

    public static String of(String title) {
        StringBuilder out = new StringBuilder();
        for (char c : title.trim().toLowerCase(Locale.ROOT).toCharArray()) {
            int cyr = CYR.indexOf(c);
            if (cyr >= 0) {
                out.append(LAT[cyr]);
            } else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                out.append(c);
            } else if (out.length() > 0 && out.charAt(out.length() - 1) != '_') {
                out.append('_');
            }
        }
        if (out.length() > MAX) out.setLength(MAX);
        while (out.length() > 0 && out.charAt(out.length() - 1) == '_') out.setLength(out.length() - 1);
        if (out.length() > 0) return isReserved(out.toString()) ? out + "_tag" : out.toString();
        // Scripts we do not transliterate still need distinct folders.
        return title.trim().isEmpty() ? INBOX : "tag_" + Integer.toHexString(title.trim().hashCode());
    }

    private static boolean isReserved(String s) {
        return s.matches("con|prn|aux|nul|com[0-9]|lpt[0-9]");
    }
}
