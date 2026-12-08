/** One investment by one investor in one campaign. */
public class Investment {
    public static final String ACTIVE = "ACTIVE";       // money held in escrow
    public static final String CANCELLED = "CANCELLED"; // investor cancelled while LIVE
    public static final String ISSUED = "ISSUED";       // campaign FUNDED, units issued
    public static final String REFUNDED = "REFUNDED";   // campaign FAILED, WITHDRAWN or REMOVED

    private String id;
    private String investorUsername;
    private String campaignId;
    private double amount;
    private String date;
    private String status;
    private double units;
    private double received;   // revenue share repayments received so far

    public Investment(String id, String investorUsername, String campaignId, double amount,
                      String date, String status, double units, double received) {
        this.id = id;
        this.investorUsername = investorUsername;
        this.campaignId = campaignId;
        this.amount = amount;
        this.date = date;
        this.status = status;
        this.units = units;
        this.received = received;
    }

    public String getId() { return id; }
    public String getInvestorUsername() { return investorUsername; }
    public String getCampaignId() { return campaignId; }
    public double getAmount() { return amount; }
    public String getDate() { return date; }
    public String getStatus() { return status; }
    public double getUnits() { return units; }
    public double getReceived() { return received; }

    public void setStatus(String status) { this.status = status; }
    public void setUnits(double units) { this.units = units; }
    public void setReceived(double received) { this.received = Util.round2(received); }

    /** id|investor|campaignId|amount|date|status|units|received */
    public String toFileLine() {
        return id + "|" + investorUsername + "|" + campaignId + "|" + Util.money2(amount) + "|" + date + "|"
                + status + "|" + Util.trimNumber(units) + "|" + Util.money2(received);
    }
}
