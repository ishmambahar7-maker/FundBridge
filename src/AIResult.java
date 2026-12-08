/**
 * One parsed AI reply: a badge (score, recommendation or risk level), up to 3 sections
 * of bullet points, and the full raw text. If the reply ignores the format, the badge
 * is "Unknown" and the page shows the raw text in full.
 */
public class AIResult {
    public static final String UNKNOWN = "Unknown";

    private String feature;
    private String badge;
    private String[] sectionNames;
    private String[][] sectionItems;   // 2D array: one row of bullet points per section
    private String raw;

    public AIResult(String feature, String badge, String[] sectionNames, String[][] sectionItems, String raw) {
        this.feature = feature;
        this.badge = badge;
        this.sectionNames = sectionNames;
        this.sectionItems = sectionItems;
        this.raw = raw;
    }

    public String getFeature() { return feature; }
    public String getBadge() { return badge; }
    public boolean isFormatted() { return !badge.equals(UNKNOWN); }
    public int getSectionCount() { return sectionNames.length; }
    public String getSectionName(int i) { return sectionNames[i]; }
    public String[] getSectionItems(int i) { return sectionItems[i]; }
    public String getRaw() { return raw; }
}
