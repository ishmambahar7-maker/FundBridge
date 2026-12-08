/**
 * Builds JSON replies for the web pages by hand, with no library.
 * Usage:  new Json().add("ok", true).add("name", "Aisha").toString()
 *   gives {"ok":true,"name":"Aisha"}
 */
public class Json {
    private String text = "";

    public Json add(String key, String value) {
        return addRaw(key, quote(value));
    }

    public Json add(String key, double value) {
        return addRaw(key, number(value));
    }

    public Json add(String key, int value) {
        return addRaw(key, "" + value);
    }

    public Json add(String key, boolean value) {
        return addRaw(key, value ? "true" : "false");
    }

    /** Adds a value that is already JSON (an object or an array). */
    public Json addRaw(String key, String rawJson) {
        if (!text.isEmpty()) text += ",";
        text += quote(key) + ":" + rawJson;
        return this;
    }

    @Override
    public String toString() {
        return "{" + text + "}";
    }

    /** A JSON string: "..." with \ " and control characters escaped. */
    public static String quote(String s) {
        if (s == null) return "\"\"";
        String out = "\"";
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"') out += "\\\"";
            else if (ch == '\\') out += "\\\\";
            else if (ch == '\n') out += "\\n";
            else if (ch == '\r') out += "";
            else if (ch == '\t') out += "\\t";
            else if (ch < 32) out += " ";
            else out += ch;
        }
        return out + "\"";
    }

    /** Whole numbers without .0, others with up to 4 decimals. */
    public static String number(double d) {
        if (d == (long) d) return "" + (long) d;
        return "" + (Math.round(d * 10000) / 10000.0);
    }

    /** [item,item,...] where each item is already JSON. */
    public static String array(String[] rawItems) {
        String out = "[";
        for (int i = 0; i < rawItems.length; i++) {
            if (i > 0) out += ",";
            out += rawItems[i];
        }
        return out + "]";
    }

    /** ["a","b",...] from plain strings. */
    public static String stringArray(String[] items) {
        String[] quoted = new String[items.length];
        for (int i = 0; i < items.length; i++) quoted[i] = quote(items[i]);
        return array(quoted);
    }
}
