/** An investor's report about a LIVE campaign, sent to the admin (saved in flags.txt). */
public class CampaignReport {
    public static final String[] REASONS = {
        "Website or product does not exist",
        "Claims look false or exaggerated",
        "Founder identity looks fake",
        "Misleading promises of returns",
        "Other"
    };

    private String campaignId;
    private String investorUsername;
    private String date;
    private String reason;
    private boolean reporterInvested;

    public CampaignReport(String campaignId, String investorUsername, String date, String reason,
                          boolean reporterInvested) {
        this.campaignId = campaignId;
        this.investorUsername = investorUsername;
        this.date = date;
        this.reason = reason;
        this.reporterInvested = reporterInvested;
    }

    public String getCampaignId() { return campaignId; }
    public String getInvestorUsername() { return investorUsername; }
    public String getDate() { return date; }
    public String getReason() { return reason; }
    public boolean isReporterInvested() { return reporterInvested; }

    /** campaignId|investor|date|reason|invested */
    public String toFileLine() {
        return campaignId + "|" + investorUsername + "|" + date + "|" + reason + "|" + reporterInvested;
    }
}
