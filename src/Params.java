/**
 * The fields of one request (a form or a button click), stored as two parallel arrays:
 * keys[i] goes with values[i]. The Server fills it from the browser's request.
 */
public class Params {
    private String[] keys = new String[100];
    private String[] values = new String[100];
    private int count = 0;

    public void add(String key, String value) {
        if (count == keys.length) {
            String[] biggerKeys = new String[keys.length * 2];
            String[] biggerValues = new String[keys.length * 2];
            for (int i = 0; i < count; i++) {
                biggerKeys[i] = keys[i];
                biggerValues[i] = values[i];
            }
            keys = biggerKeys;
            values = biggerValues;
        }
        keys[count] = key;
        values[count] = value;
        count++;
    }

    /** The value for a key, or "" if it was not sent. */
    public String get(String key) {
        for (int i = 0; i < count; i++) {
            if (keys[i].equals(key)) return values[i];
        }
        return "";
    }

    public boolean has(String key) {
        for (int i = 0; i < count; i++) {
            if (keys[i].equals(key)) return true;
        }
        return false;
    }

    /** Tick boxes send "true" when ticked. */
    public boolean isTicked(String key) {
        return get(key).equals("true");
    }

    /**
     * Reads a form body like "username=ishmam&amount=500" into a Params object.
     * %XX codes and + are turned back into the characters the user typed.
     */
    public static Params fromForm(String body) {
        Params p = new Params();
        if (body == null || body.isEmpty()) return p;
        String[] pairs = body.split("&");
        for (int i = 0; i < pairs.length; i++) {
            if (pairs[i].isEmpty()) continue;
            int eq = pairs[i].indexOf('=');
            if (eq < 0) p.add(decode(pairs[i]), "");
            else p.add(decode(pairs[i].substring(0, eq)), decode(pairs[i].substring(eq + 1)));
        }
        return p;
    }

    /** URL decoding: + is a space and %E2%82%AC style codes are UTF-8 bytes. */
    public static String decode(String s) {
        byte[] bytes = new byte[s.length()];
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '+') {
                bytes[n] = (byte) ' ';
                n++;
            } else if (ch == '%' && i + 2 < s.length()) {
                try {
                    bytes[n] = (byte) Integer.parseInt(s.substring(i + 1, i + 3), 16);
                    n++;
                    i += 2;
                } catch (NumberFormatException e) {
                    bytes[n] = (byte) ch;
                    n++;
                }
            } else {
                bytes[n] = (byte) ch;
                n++;
            }
        }
        return new String(bytes, 0, n, java.nio.charset.StandardCharsets.UTF_8);
    }

    public int getCount() { return count; }
    public String getKey(int i) { return keys[i]; }
    public String getValue(int i) { return values[i]; }
}
