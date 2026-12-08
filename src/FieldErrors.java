/**
 * A list of form errors, one per field, so the page can show each message
 * directly above its own box. Two parallel arrays with one counter (no Collections).
 */
public class FieldErrors {
    private String[] fields = new String[40];
    private String[] messages = new String[40];
    private int count = 0;

    /** Adds an error, keeping only the first error for each field. */
    public void add(String field, String message) {
        if (has(field) || count == fields.length) return;
        fields[count] = field;
        messages[count] = message;
        count++;
    }

    public boolean has(String field) {
        for (int i = 0; i < count; i++) {
            if (fields[i].equals(field)) return true;
        }
        return false;
    }

    public boolean hasErrors() { return count > 0; }
    public int getCount() { return count; }
    public String getField(int i) { return fields[i]; }
    public String getMessage(int i) { return messages[i]; }

    /** All messages on separate lines, used as the InvalidInputException message. */
    public String toText() {
        String text = "";
        for (int i = 0; i < count; i++) {
            if (i > 0) text += "\n";
            text += messages[i];
        }
        return text;
    }
}
