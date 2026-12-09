import java.time.LocalDate;

/**
 * The secondary market: investors sell shares they own to other investors.
 * Modelled on real platforms (Seedrs, StartEngine Secondary):
 * - only equity shares, only after the campaign is FUNDED and the shares are issued
 * - a lock-up period after funding before trading starts
 * - the buyer passes the same checks as a normal investment (limits, wallet)
 * Trades move shares between investors; they never change what the campaign raised.
 */
public class MarketManager {
    public static final int LOCKUP_DAYS = 30;
    public static final double MIN_PRICE_RATE = 0.10;   // lowest price: 10% of the campaign's share price
    public static final double MAX_PRICE_RATE = 10.0;   // highest price: 10x the campaign's share price

    private Listing[] listings = new Listing[50];
    private int listingCount = 0;
    private int nextListingNumber = 1;

    private Trade[] trades = new Trade[50];
    private int tradeCount = 0;
    private int nextTradeNumber = 1;

    private CampaignManager campaigns;
    private UserManager users;
    private WalletManager wallets;
    private InvestmentManager investments;

    public MarketManager(CampaignManager campaigns, UserManager users, WalletManager wallets, InvestmentManager investments) {
        this.campaigns = campaigns;
        this.users = users;
        this.wallets = wallets;
        this.investments = investments;
    }

    // =====================================================================
    //  Sell: list shares
    // =====================================================================

    public Listing list(String username, String campaignId, String sharesText, String priceText)
            throws InvalidInputException, CampaignStateException, InvestmentLimitException {
        EquityCampaign c = tradeable(campaignId);
        if (users.findInvestor(username) == null) throw new InvestmentLimitException("Only investors can sell shares.");

        int shares = Util.parseWhole(sharesText, "Number of shares");
        if (shares < 1) throw new InvalidInputException("List at least 1 share.");
        int free = (int) sharesOwned(username, c.getId()) - sharesListed(username, c.getId());
        if (shares > free) {
            throw new InvestmentLimitException("You can list at most " + Math.max(0, free) + " shares of " + c.getCompany()
                    + " (shares you own that are not already listed).");
        }

        double price = Util.parseAmount(priceText, "Price per share");
        double low = c.getPricePerShare() * MIN_PRICE_RATE;
        double high = c.getPricePerShare() * MAX_PRICE_RATE;
        if (price < low || price > high) {
            throw new InvalidInputException("Price per share must be between " + Util.money(low) + " and " + Util.money(high)
                    + " (10% to 10x the campaign price of " + Util.money(c.getPricePerShare()) + ").");
        }
        price = Math.round(price * 10000) / 10000.0;   // at most 4 decimals

        String id = "L" + String.format("%03d", nextListingNumber);
        Listing l = new Listing(id, c.getId(), username, shares, shares, price, PlatformClock.todayText(), Listing.OPEN);
        addListing(l);
        return l;
    }

    public void cancel(String username, String listingId) throws InvalidInputException {
        Listing l = find(listingId);
        if (l == null || !l.getSellerUsername().equalsIgnoreCase(username)) {
            throw new InvalidInputException("No listing " + listingId + " of yours.");
        }
        if (!l.isOpen()) throw new InvalidInputException("Listing " + listingId + " is already " + l.getStatus() + ".");
        l.setStatus(Listing.CANCELLED);
    }

    // =====================================================================
    //  Buy
    // =====================================================================

    /** Buys shares from a listing, with the same checks as a normal investment. */
    public Trade buy(String username, String listingId, String sharesText)
            throws InvalidInputException, CampaignStateException, InvestmentLimitException, InsufficientFundsException {
        Listing l = find(listingId);
        if (l == null || !l.isOpen()) throw new InvalidInputException("This listing is no longer available.");
        EquityCampaign c = tradeable(l.getCampaignId());

        Investor buyer = users.findInvestor(username);
        if (buyer == null) throw new InvestmentLimitException("Only investors can buy shares.");
        if (!buyer.isActive()) throw new InvestmentLimitException("This account is suspended and cannot buy shares.");
        if (l.getSellerUsername().equalsIgnoreCase(username)) throw new InvestmentLimitException("You cannot buy your own listing.");
        if (c.getFounderUsername().equalsIgnoreCase(username)) {
            throw new InvestmentLimitException("A founder cannot buy shares of their own company here.");
        }

        int shares = Util.parseWhole(sharesText, "Number of shares");
        if (shares < 1 || shares > l.getRemaining()) {
            throw new InvalidInputException("Buy between 1 and " + l.getRemaining() + " shares from this listing.");
        }
        double cost = Util.round2(shares * l.getPricePerShare());

        // the same yearly limit as investing in a campaign
        double yearlyLeft = buyer.getYearlyLimit() - investments.investedLast12Months(username);
        if (cost > yearlyLeft + 0.001) {
            throw new InvestmentLimitException("Retail limit: buying these shares (" + Util.money(cost) + ") would go over your limit of "
                    + Util.money(buyer.getYearlyLimit()) + " in 12 months. You have " + Util.money(Math.max(0, yearlyLeft)) + " left.");
        }
        // the seller must still own the shares (they may have sold some elsewhere meanwhile)
        if (sharesOwned(l.getSellerUsername(), c.getId()) < shares) {
            l.setStatus(Listing.CANCELLED);
            throw new CampaignStateException("The seller no longer owns these shares, so the listing was closed.");
        }

        wallets.take(username, cost, Transaction.BUY, c.getId(),
                "Bought " + shares + " shares of " + c.getCompany() + " at " + Util.money(l.getPricePerShare()));

        double costBasis = takeSharesFromSeller(l.getSellerUsername(), c.getId(), shares);
        Investment holding = investments.addHolding(username, c.getId(), cost, shares, Investment.SECONDARY);

        Trade t = new Trade("X" + String.format("%03d", nextTradeNumber), l.getId(), c.getId(), l.getSellerUsername(),
                username, shares, l.getPricePerShare(), costBasis, PlatformClock.todayText());
        addTrade(t);

        String gain = t.getGain() >= 0 ? "profit " + Util.money(t.getGain()) : "loss " + Util.money(-t.getGain());
        wallets.give(l.getSellerUsername(), cost, Transaction.SELL, c.getId(),
                "Sold " + shares + " shares of " + c.getCompany() + " at " + Util.money(l.getPricePerShare()) + " (" + gain + ")");

        l.setRemaining(l.getRemaining() - shares);
        if (l.getRemaining() == 0) l.setStatus(Listing.FILLED);
        investments.recountHolders(c);
        if (holding == null) throw new InvalidInputException("Could not record the new holding.");
        return t;
    }

    /**
     * Removes shares from the seller's holdings, oldest first, and returns what the seller
     * originally paid for them (their cost basis), so the profit or loss can be worked out.
     */
    private double takeSharesFromSeller(String seller, String campaignId, int shares) {
        Investment[] holdings = investments.getHoldings(seller);
        double costBasis = 0;
        int need = shares;
        for (int i = holdings.length - 1; i >= 0 && need > 0; i--) {   // getHoldings is newest first, so go backwards
            Investment inv = holdings[i];
            if (!inv.getCampaignId().equals(campaignId) || !inv.getStatus().equals(Investment.ISSUED)) continue;
            int take = (int) Math.min(inv.getUnits(), need);
            double part = inv.getAmount() * take / inv.getUnits();
            costBasis += part;
            inv.setUnits(inv.getUnits() - take);
            inv.setAmount(inv.getAmount() - part);
            if (inv.getUnits() <= 0) inv.setStatus(Investment.SOLD);
            need -= take;
        }
        return Util.round2(costBasis);
    }

    /** The campaign must be equity, FUNDED and past its lock-up. */
    private EquityCampaign tradeable(String campaignId) throws CampaignStateException {
        Campaign c = campaigns.findOrThrow(campaignId);
        if (!(c instanceof EquityCampaign)) {
            throw new CampaignStateException("Only equity shares can be traded. SAFE and revenue share holdings cannot be resold.");
        }
        if (!c.getStatus().equals(Campaign.FUNDED)) {
            throw new CampaignStateException("Shares can only be traded after the campaign is FUNDED (this one is " + c.getStatus() + ").");
        }
        String unlock = getUnlockDate(c);
        if (!unlock.isEmpty() && PlatformClock.today().isBefore(LocalDate.parse(unlock))) {
            throw new CampaignStateException("Shares of " + c.getCompany() + " are locked until " + unlock
                    + " (" + LOCKUP_DAYS + " days after funding).");
        }
        return (EquityCampaign) c;
    }

    /** The day trading opens: funded date + lock-up. "" if not known. */
    public String getUnlockDate(Campaign c) {
        if (c.getFundedDate().isEmpty()) return "";
        return LocalDate.parse(c.getFundedDate()).plusDays(LOCKUP_DAYS).toString();
    }

    public boolean isTradeable(Campaign c) {
        try {
            tradeable(c.getId());
            return true;
        } catch (CampaignStateException e) {
            return false;
        }
    }

    /** Company sold or shut down: every open listing closes. */
    public void cancelAllFor(String campaignId, String reason) {
        for (int i = 0; i < listingCount; i++) {
            if (listings[i].getCampaignId().equals(campaignId) && listings[i].isOpen()) listings[i].setStatus(Listing.CANCELLED);
        }
    }

    // =====================================================================
    //  Numbers for the pages
    // =====================================================================

    public double sharesOwned(String username, String campaignId) {
        Investment[] holdings = investments.getHoldings(username);
        double total = 0;
        for (int i = 0; i < holdings.length; i++) {
            if (holdings[i].getCampaignId().equals(campaignId) && holdings[i].getStatus().equals(Investment.ISSUED)) {
                total += holdings[i].getUnits();
            }
        }
        return total;
    }

    public int sharesListed(String username, String campaignId) {
        int total = 0;
        for (int i = 0; i < listingCount; i++) {
            Listing l = listings[i];
            if (l.isOpen() && l.getCampaignId().equals(campaignId) && l.getSellerUsername().equalsIgnoreCase(username)) {
                total += l.getRemaining();
            }
        }
        return total;
    }

    /** The latest trade price, or the campaign's own share price if nobody has traded yet. */
    public double getLastPrice(EquityCampaign c) {
        for (int i = tradeCount - 1; i >= 0; i--) {
            if (trades[i].getCampaignId().equals(c.getId())) return trades[i].getPricePerShare();
        }
        return c.getPricePerShare();
    }

    /** Total profit (or loss, if negative) a user has made by selling shares. */
    public double getRealisedGain(String username) {
        double total = 0;
        for (int i = 0; i < tradeCount; i++) {
            if (trades[i].getSellerUsername().equalsIgnoreCase(username)) total += trades[i].getGain();
        }
        return Util.round2(total);
    }

    /** Money a user received from selling shares. */
    public double getSaleProceeds(String username) {
        double total = 0;
        for (int i = 0; i < tradeCount; i++) {
            if (trades[i].getSellerUsername().equalsIgnoreCase(username)) total += trades[i].getTotal();
        }
        return Util.round2(total);
    }

    public Listing[] getOpenListings(String campaignId) {
        Listing[] result = new Listing[listingCount];
        int n = 0;
        for (int i = 0; i < listingCount; i++) {
            Listing l = listings[i];
            if (l.isOpen() && (campaignId.isEmpty() || l.getCampaignId().equals(campaignId))) {
                result[n] = l;
                n++;
            }
        }
        return shrinkListings(result, n);
    }

    public Listing[] getListingsBy(String username) {
        Listing[] result = new Listing[listingCount];
        int n = 0;
        for (int i = listingCount - 1; i >= 0; i--) {
            if (listings[i].getSellerUsername().equalsIgnoreCase(username)) {
                result[n] = listings[i];
                n++;
            }
        }
        return shrinkListings(result, n);
    }

    /** Trades in one campaign, oldest first (for the price chart). */
    public Trade[] getTrades(String campaignId) {
        Trade[] result = new Trade[tradeCount];
        int n = 0;
        for (int i = 0; i < tradeCount; i++) {
            if (trades[i].getCampaignId().equals(campaignId)) {
                result[n] = trades[i];
                n++;
            }
        }
        Trade[] exact = new Trade[n];
        for (int i = 0; i < n; i++) exact[i] = result[i];
        return exact;
    }

    private Listing[] shrinkListings(Listing[] items, int n) {
        Listing[] exact = new Listing[n];
        for (int i = 0; i < n; i++) exact[i] = items[i];
        return exact;
    }

    public Listing find(String id) {
        for (int i = 0; i < listingCount; i++) {
            if (listings[i].getId().equalsIgnoreCase(id)) return listings[i];
        }
        return null;
    }

    // =====================================================================
    //  Adding (also used by FileManager)
    // =====================================================================

    public void addListing(Listing l) {
        if (listingCount == listings.length) {
            Listing[] bigger = new Listing[listings.length * 2];
            for (int i = 0; i < listingCount; i++) bigger[i] = listings[i];
            listings = bigger;
        }
        listings[listingCount] = l;
        listingCount++;
        int number = idNumber(l.getId());
        if (number >= nextListingNumber) nextListingNumber = number + 1;
    }

    public void addTrade(Trade t) {
        if (tradeCount == trades.length) {
            Trade[] bigger = new Trade[trades.length * 2];
            for (int i = 0; i < tradeCount; i++) bigger[i] = trades[i];
            trades = bigger;
        }
        trades[tradeCount] = t;
        tradeCount++;
        int number = idNumber(t.getId());
        if (number >= nextTradeNumber) nextTradeNumber = number + 1;
    }

    private int idNumber(String id) {
        try {
            return Integer.parseInt(id.substring(1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public int getListingCount() { return listingCount; }
    public Listing getListing(int i) { return listings[i]; }
    public int getTradeCount() { return tradeCount; }
    public Trade getTrade(int i) { return trades[i]; }
}
