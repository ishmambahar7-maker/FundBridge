/** One rejected application, kept so the 3-rejections-in-6-months rule can be checked by registration number. */
public class Rejection {
    private String regNo;
    private String campaignId;
    private String date;     // YYYY-MM-DD
    private String reason;
    private String reviewer;

    public Rejection(String regNo, String campaignId, String date, String reason, String reviewer) {
        this.regNo = regNo;
        this.campaignId = campaignId;
        this.date = date;
        this.reason = reason;
        this.reviewer = reviewer;
    }

    public String getRegNo() { return regNo; }
    public String getCampaignId() { return campaignId; }
    public String getDate() { return date; }
    public String getReason() { return reason; }
    public String getReviewer() { return reviewer; }

    /** regNo|campaignId|date|reason|reviewer */
    public String toFileLine() {
        return regNo + "|" + campaignId + "|" + date + "|" + reason + "|" + reviewer;
    }
}
