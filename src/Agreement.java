/** A record that a user accepted one legal text (saved to agreements.txt). */
public class Agreement {
    private String username;
    private String textName;   // PLATFORM_TERMS, FOUNDER_DECLARATION or RISK_ACKNOWLEDGEMENT
    private int version;
    private String timestamp;  // YYYY-MM-DD HH:MM

    public Agreement(String username, String textName, int version, String timestamp) {
        this.username = username;
        this.textName = textName;
        this.version = version;
        this.timestamp = timestamp;
    }

    public String getUsername() { return username; }
    public String getTextName() { return textName; }
    public int getVersion() { return version; }
    public String getTimestamp() { return timestamp; }

    /** username|text|version|timestamp */
    public String toFileLine() {
        return username + "|" + textName + "|" + version + "|" + timestamp;
    }
}
