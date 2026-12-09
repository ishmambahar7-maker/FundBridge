/** An investor's offer to sell some of their shares on the secondary market. */
public class Listing {
    public static final String OPEN = "OPEN";
    public static final String FILLED = "FILLED";         // every share sold
    public static final String CANCELLED = "CANCELLED";   // by the seller, or because the company was sold

    private String id;
    private String campaignId;
    private String sellerUsername;
    private int shares;            // shares offered
    private int remaining;         // shares not sold yet
    private double pricePerShare;
    private String date;
    private String status;

    public Listing(String id, String campaignId, String sellerUsername, int shares, int remaining,
                   double pricePerShare, String date, String status) {
        this.id = id;
        this.campaignId = campaignId;
        this.sellerUsername = sellerUsername;
        this.shares = shares;
        this.remaining = remaining;
        this.pricePerShare = pricePerShare;
        this.date = date;
        this.status = status;
    }

    public String getId() { return id; }
    public String getCampaignId() { return campaignId; }
    public String getSellerUsername() { return sellerUsername; }
    public int getShares() { return shares; }
    public int getRemaining() { return remaining; }
    public double getPricePerShare() { return pricePerShare; }
    public String getDate() { return date; }
    public String getStatus() { return status; }
    public boolean isOpen() { return status.equals(OPEN); }

    public void setRemaining(int remaining) { this.remaining = remaining; }
    public void setStatus(String status) { this.status = status; }

    /** id|campaignId|seller|shares|remaining|pricePerShare|date|status */
    public String toFileLine() {
        return id + "|" + campaignId + "|" + sellerUsername + "|" + shares + "|" + remaining + "|"
                + pricePerShare + "|" + date + "|" + status;
    }
}
