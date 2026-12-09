/** One money movement in a wallet's history. */
public class Transaction {
    public static final String DEPOSIT = "DEPOSIT";
    public static final String INVEST = "INVEST";
    public static final String CANCEL = "CANCEL";
    public static final String REFUND = "REFUND";
    public static final String ISSUE = "ISSUE";
    public static final String PAYOUT = "PAYOUT";
    public static final String EXIT = "EXIT";       // paid out when the company was sold
    public static final String BUY = "BUY";         // bought shares on the secondary market
    public static final String SELL = "SELL";       // sold shares on the secondary market

    private String id;
    private String username;
    private String date;
    private String type;
    private double amount;
    private String campaignId;
    private String note;

    public Transaction(String id, String username, String date, String type, double amount,
                       String campaignId, String note) {
        this.id = id;
        this.username = username;
        this.date = date;
        this.type = type;
        this.amount = amount;
        this.campaignId = campaignId;
        this.note = note;
    }

    public String getId() { return id; }
    public String getUsername() { return username; }
    public String getDate() { return date; }
    public String getType() { return type; }
    public double getAmount() { return amount; }
    public String getCampaignId() { return campaignId; }
    public String getNote() { return note; }

    /** id|username|date|type|amount|campaignId|note */
    public String toFileLine() {
        return id + "|" + username + "|" + date + "|" + type + "|" + Util.money2(amount) + "|"
                + campaignId + "|" + note;
    }
}
