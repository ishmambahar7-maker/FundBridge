/** A founder's news post to investors (after launch), saved in updates.txt. */
public class Update {
    private String id;
    private String campaignId;
    private String founderUsername;
    private String date;
    private String title;
    private String body;

    public Update(String id, String campaignId, String founderUsername, String date, String title, String body) {
        this.id = id;
        this.campaignId = campaignId;
        this.founderUsername = founderUsername;
        this.date = date;
        this.title = title;
        this.body = body;
    }

    public String getId() { return id; }
    public String getCampaignId() { return campaignId; }
    public String getFounderUsername() { return founderUsername; }
    public String getDate() { return date; }
    public String getTitle() { return title; }
    public String getBody() { return body; }

    /** id|campaignId|founder|date|title|body */
    public String toFileLine() {
        return id + "|" + campaignId + "|" + founderUsername + "|" + date + "|" + title + "|" + body;
    }
}
