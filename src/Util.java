import java.time.LocalDate;

/** Small helpers for money formatting, cleaning typed text and parsing numbers. */
public class Util {

    /** $12,500.00 for the screens. */
    public static String money(double amount) {
        return String.format("$%,.2f", amount);
    }

    /** Whole dollars with commas: $77,777 */
    public static String wholeMoney(double amount) {
        return String.format("$%,.0f", amount);
    }

    /** Short valuations: $6M, $1.5M, $750,000 */
    public static String shortMoney(double amount) {
        if (amount >= 1000000) {
            double millions = Math.round(amount / 100000) / 10.0;   // one decimal place
            if (millions == (long) millions) return "$" + (long) millions + "M";
            return "$" + millions + "M";
        }
        return wholeMoney(amount);
    }

    /** 12500.00 for the .txt files (no $ or commas). */
    public static String money2(double amount) {
        return String.format("%.2f", amount);
    }

    public static double round2(double amount) {
        return Math.round(amount * 100) / 100.0;
    }

    /** 1.5 stays 1.5, 900000.0 becomes 900000 (for share counts and percentages). */
    public static String trimNumber(double d) {
        if (d == (long) d) return "" + (long) d;
        return "" + d;
    }

    /**
     * Removes | ; ~ and new lines from typed text so user input can never break a file.
     * Also trims spaces and turns null into "".
     */
    public static String clean(String text) {
        if (text == null) return "";
        String out = "";
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '|' || ch == ';' || ch == '~') continue;
            if (ch == '\n' || ch == '\r' || ch == '\t') out += " ";
            else out += ch;
        }
        return out.trim();
    }

    public static boolean isBlank(String text) {
        return text == null || text.trim().isEmpty();
    }

    /** A link must start with http:// or https:// and contain a dot after that. */
    public static boolean looksLikeLink(String text) {
        if (text == null) return false;
        String t = text.trim().toLowerCase();
        String rest;
        if (t.indexOf("https://") == 0) rest = t.substring(8);
        else if (t.indexOf("http://") == 0) rest = t.substring(7);
        else return false;
        return rest.indexOf('.') > 0 && rest.indexOf(' ') < 0;
    }

    /** Parses a number typed by a user, giving a clear message naming the field if it fails. */
    public static double parseAmount(String text, String fieldName) throws InvalidInputException {
        if (isBlank(text)) throw new InvalidInputException(fieldName + " is required.");
        String t = text.trim().replace(",", "").replace("$", "");
        try {
            double d = Double.parseDouble(t);
            if (!Double.isFinite(d)) throw new NumberFormatException();
            return d;
        } catch (NumberFormatException e) {
            throw new InvalidInputException(fieldName + " must be a number.");
        }
    }

    public static int parseWhole(String text, String fieldName) throws InvalidInputException {
        double d = parseAmount(text, fieldName);
        if (d != (long) d) throw new InvalidInputException(fieldName + " must be a whole number.");
        return (int) d;
    }

    /** Checks YYYY-MM-DD and that it is a real date. */
    public static LocalDate parseDate(String text, String fieldName) throws InvalidInputException {
        if (isBlank(text)) throw new InvalidInputException(fieldName + " is required.");
        try {
            return LocalDate.parse(text.trim());
        } catch (Exception e) {
            throw new InvalidInputException(fieldName + " must be a date in the form YYYY-MM-DD.");
        }
    }

    /** Copies the first count items into an array of exactly that size. */
    public static String[] shrink(String[] items, int count) {
        String[] result = new String[count];
        for (int i = 0; i < count; i++) result[i] = items[i];
        return result;
    }

    /** Turns "C7" style counters into fixed-width ids: nextId("C", 7) = "C007". */
    public static String nextId(String prefix, int number) {
        return prefix + String.format("%03d", number);
    }
}
