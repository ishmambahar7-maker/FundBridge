/** One completed sale on the secondary market. costBasis is what the seller originally paid for these shares. */
public class Trade {
    private String id;
    private String listingId;
    private String campaignId;
    private String sellerUsername;
    private String buyerUsername;
    private int shares;
    private double pricePerShare;
    private double costBasis;
    private String date;

    public Trade(String id, String listingId, String campaignId, String sellerUsername, String buyerUsername,
                 int shares, double pricePerShare, double costBasis, String date) {
        this.id = id;
        this.listingId = listingId;
        this.campaignId = campaignId;
        this.sellerUsername = sellerUsername;
        this.buyerUsername = buyerUsername;
        this.shares = shares;
        this.pricePerShare = pricePerShare;
        this.costBasis = costBasis;
        this.date = date;
    }

    public String getId() { return id; }
    public String getListingId() { return listingId; }
    public String getCampaignId() { return campaignId; }
    public String getSellerUsername() { return sellerUsername; }
    public String getBuyerUsername() { return buyerUsername; }
    public int getShares() { return shares; }
    public double getPricePerShare() { return pricePerShare; }
    public double getCostBasis() { return costBasis; }
    public String getDate() { return date; }

    /** What the buyer paid and the seller received. */
    public double getTotal() {
        return Util.round2(shares * pricePerShare);
    }

    /** The seller's profit (positive) or loss (negative) on this sale. */
    public double getGain() {
        return Util.round2(getTotal() - costBasis);
    }

    /** id|listingId|campaignId|seller|buyer|shares|pricePerShare|costBasis|date */
    public String toFileLine() {
        return id + "|" + listingId + "|" + campaignId + "|" + sellerUsername + "|" + buyerUsername + "|"
                + shares + "|" + pricePerShare + "|" + Util.money2(costBasis) + "|" + date;
    }
}
