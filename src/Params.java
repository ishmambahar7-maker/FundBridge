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

    public int getCount() { return count; }
    public String getKey(int i) { return keys[i]; }
    public String getValue(int i) { return values[i]; }
}
