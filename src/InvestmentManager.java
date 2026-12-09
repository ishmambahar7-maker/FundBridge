import java.time.LocalDate;

/**
 * Every investment: investing with all limit checks, cancelling, and issuing or
 * refunding at the deadline. All money maths is done here in Java, never by the AI.
 */
public class InvestmentManager {
    public static final double PLATFORM_FEE_RATE = 0.05;
    public static final int CANCEL_CUTOFF_DAYS = 2;

    private Investment[] investments = new Investment[100];
    private int investmentCount = 0;
    private int nextNumber = 1;

    private CampaignManager campaigns;
    private UserManager users;
    private WalletManager wallets;
    private MarketManager market;   // set after it is made, so exits can close open listings

    public void setMarketManager(MarketManager market) {
        this.market = market;
    }

    public InvestmentManager(CampaignManager campaigns, UserManager users, WalletManager wallets) {
        this.campaigns = campaigns;
        this.users = users;
        this.wallets = wallets;
    }

    // =====================================================================
    //  Invest
    // =====================================================================

    /**
     * Invests after checking every rule, in this order: who is investing, risk tick,
     * campaign status, amount, minimum, maximum left, yearly limit, wallet balance.
     */
    public Investment invest(String username, String campaignId, String amountText, boolean riskTicked)
            throws InvalidInputException, CampaignStateException, InvestmentLimitException, InsufficientFundsException {
        Campaign c = campaigns.findOrThrow(campaignId);
        Investor investor = checkInvestor(username, c);

        if (!riskTicked) {
            throw new InvestmentLimitException("Tick the risk acknowledgement before investing. It is required every time.");
        }
        if (!c.isAcceptingMoney()) {
            throw new CampaignStateException("This campaign is " + c.getStatus() + ". Only LIVE campaigns accept money.");
        }

        double amount = Util.round2(Util.parseAmount(amountText, "Amount"));
        if (amount <= 0) throw new InvalidInputException("Amount must be more than $0.");

        double cost = checkLimits(investor, c, amount);
        double units = c.calculateUnits(amount);

        wallets.take(username, cost, Transaction.INVEST, c.getId(), describeUnits(c, units, cost));

        String id = Util.nextId("I", nextNumber);
        Investment inv = new Investment(id, username, c.getId(), cost, PlatformClock.todayText(),
                Investment.ACTIVE, units, 0);
        addInvestment(inv);
        recalculate(c);
        users.recordAgreement(username, LegalTexts.RISK_ACKNOWLEDGEMENT_NAME);
        return inv;
    }

    /** The investor must exist, be active, be an Investor and not be the campaign's founder. */
    private Investor checkInvestor(String username, Campaign c) throws InvestmentLimitException {
        if (c.getFounderUsername().equalsIgnoreCase(username)) {
            throw new InvestmentLimitException("A founder cannot invest in their own campaign.");
        }
        Investor investor = users.findInvestor(username);
        if (investor == null) {
            throw new InvestmentLimitException("Only investor accounts can invest.");
        }
        if (!investor.isActive()) {
            throw new InvestmentLimitException("This account is suspended and cannot invest.");
        }
        return investor;
    }

    /** Applies every investing rule and returns the exact cost to charge. */
    private double checkLimits(Investor investor, Campaign c, double amount) throws InvestmentLimitException {
        if (amount < c.getMinInvestment()) {
            throw new InvestmentLimitException("The minimum investment for this campaign is " + Util.money(c.getMinInvestment()) + ".");
        }
        double cost = c.calculateCost(amount);
        if (c instanceof EquityCampaign && c.calculateUnits(amount) < 1) {
            throw new InvestmentLimitException("That amount does not buy one whole share ("
                    + Util.money(((EquityCampaign) c).getPricePerShare()) + " per share).");
        }
        double left = c.getRemainingCapacity();
        if (cost > left + 0.001) {
            throw new InvestmentLimitException("This campaign can only take " + Util.money(Math.max(0, left))
                    + " more before it reaches its maximum.");
        }
        double usedThisYear = investedLast12Months(investor.getUsername());
        double yearlyLeft = investor.getYearlyLimit() - usedThisYear;
        if (cost > yearlyLeft + 0.001) {
            throw new InvestmentLimitException("Retail limit: you can invest at most 10% of your declared income ("
                    + Util.money(investor.getYearlyLimit()) + ") in 12 months. You have " + Util.money(Math.max(0, yearlyLeft))
                    + " left.");
        }
        double inThisCampaign = investedIn(investor.getUsername(), c.getId());
        if (cost + inThisCampaign > investor.getMaxPerCampaign(c) + 0.001) {
            throw new InvestmentLimitException("This would exceed your per-campaign limit of "
                    + Util.money(investor.getMaxPerCampaign(c)) + ".");
        }
        return cost;
    }

    /**
     * What an amount would buy, calculated by Java for the invest dialog and the AI
     * "Explain This Deal" prompt. Throws if the amount breaks a rule.
     */
    public String quote(String username, String campaignId, String amountText)
            throws InvalidInputException, CampaignStateException, InvestmentLimitException {
        Campaign c = campaigns.findOrThrow(campaignId);
        Investor investor = checkInvestor(username, c);
        double amount = Util.round2(Util.parseAmount(amountText, "Amount"));
        if (amount <= 0) throw new InvalidInputException("Amount must be more than $0.");
        double cost = checkLimits(investor, c, amount);
        double units = c.calculateUnits(amount);

        String text = "Amount typed: " + Util.money(amount) + "\n";
        if (c instanceof EquityCampaign) {
            EquityCampaign eq = (EquityCampaign) c;
            text += "Price per share: " + Util.money(eq.getPricePerShare()) + "\n";
            text += "Whole shares bought: " + String.format("%,.0f", units) + "\n";
            text += "Exact cost charged: " + Util.money(cost) + "\n";
            text += "Stays in your wallet: " + Util.money(amount - cost) + "\n";
            text += "Ownership if the campaign closes at the minimum target: "
                    + String.format("%.4f", ownershipAt(eq, units, eq.getMinTarget())) + "%\n";
            text += "Ownership if it reaches the maximum: "
                    + String.format("%.4f", ownershipAt(eq, units, eq.getMaximum())) + "%";
        } else if (c instanceof SAFECampaign) {
            SAFECampaign safe = (SAFECampaign) c;
            text += "Exact cost charged: " + Util.money(cost) + "\n";
            text += "Valuation cap: " + Util.wholeMoney(safe.getValuationCap()) + "\n";
            text += "Shares now: none (a SAFE converts at the next funding round)";
        } else if (c instanceof RevenueShareCampaign) {
            RevenueShareCampaign rs = (RevenueShareCampaign) c;
            text += "Exact cost charged: " + Util.money(cost) + "\n";
            text += "Most you can be repaid: " + Util.money(units) + " (" + Util.trimNumber(rs.getMultiple()) + "x)\n";
            text += "Investors share " + Util.trimNumber(rs.getSharePercent()) + "% of monthly revenue. At the founder's "
                    + "recent average revenue of " + Util.money(c.getAverageRevenue()) + " a month, and if the campaign raises "
                    + Util.money(c.getMinTarget()) + ", your share would be about "
                    + Util.money(c.getAverageRevenue() * rs.getSharePercent() / 100 * cost / c.getMinTarget()) + " a month.";
        }
        return text;
    }

    /** Ownership % if the round ends with a given total raised (all at the same price per share). */
    private double ownershipAt(EquityCampaign eq, double shares, double totalRaised) {
        double newShares = totalRaised / eq.getPricePerShare();
        return shares / (eq.getExistingShares() + newShares) * 100;
    }

    private String describeUnits(Campaign c, double units, double cost) {
        if (c instanceof EquityCampaign) return String.format("%,.0f shares", units);
        if (c instanceof RevenueShareCampaign) return "repaid up to " + Util.money(units);
        return "SAFE " + Util.money(cost);
    }

    // =====================================================================
    //  Cancel
    // =====================================================================

    /** Allowed while LIVE with more than 2 days left, or during an early close's notice period. */
    public void cancel(String username, String investmentId) throws InvalidInputException, CampaignStateException {
        Investment inv = find(investmentId);
        if (inv == null || !inv.getInvestorUsername().equalsIgnoreCase(username)) {
            throw new InvalidInputException("No investment " + investmentId + " in your wallet.");
        }
        if (!inv.getStatus().equals(Investment.ACTIVE)) {
            throw new CampaignStateException("This investment is " + inv.getStatus() + " and cannot be cancelled.");
        }
        Campaign c = campaigns.findOrThrow(inv.getCampaignId());
        boolean closing = c.getStatus().equals(Campaign.CLOSING);
        boolean liveEnoughTime = c.getStatus().equals(Campaign.LIVE)
                && c.getDaysLeft(PlatformClock.today()) > CANCEL_CUTOFF_DAYS;
        if (!closing && !liveEnoughTime) {
            throw new CampaignStateException("You can only cancel while the campaign is LIVE and more than "
                    + CANCEL_CUTOFF_DAYS + " days remain (or during an early-close notice period).");
        }
        inv.setStatus(Investment.CANCELLED);
        wallets.give(username, inv.getAmount(), Transaction.CANCEL, c.getId(), "Investment " + inv.getId() + " cancelled");
        recalculate(c);
    }

    // =====================================================================
    //  Deadline: issue (FUNDED) or refund (FAILED, WITHDRAWN, REMOVED)
    // =====================================================================

    /** FUNDED: every ACTIVE investment becomes ISSUED; the founder gets 95% and the platform keeps 5%. */
    public void issueAll(Campaign c) {
        recalculate(c);
        c.setStatus(Campaign.FUNDED);
        c.setFundedDate(PlatformClock.todayText());
        for (int i = 0; i < investmentCount; i++) {
            Investment inv = investments[i];
            if (inv.getCampaignId().equals(c.getId()) && inv.getStatus().equals(Investment.ACTIVE)) {
                inv.setStatus(Investment.ISSUED);
                wallets.record(inv.getInvestorUsername(), Transaction.ISSUE, inv.getAmount(), c.getId(),
                        c.describeHolding(inv));
            }
        }
        double fee = Util.round2(c.getRaised() * PLATFORM_FEE_RATE);
        c.setPlatformFee(fee);
        wallets.give(c.getFounderUsername(), c.getRaised() - fee, Transaction.PAYOUT, c.getId(),
                "Funds raised " + Util.money(c.getRaised()) + " minus 5% platform fee " + Util.money(fee));
    }

    /**
     * The company was sold for exitValuation (or shut down if shutDown is true).
     * Every ISSUED holding is paid what its deal type says (polymorphism: exitPayout).
     */
    public String recordExit(String campaignId, String valuationText, boolean shutDown)
            throws InvalidInputException, CampaignStateException {
        Campaign c = campaigns.findOrThrow(campaignId);
        if (!c.getStatus().equals(Campaign.FUNDED)) {
            throw new CampaignStateException("Only a FUNDED company can be sold or shut down (this one is " + c.getStatus() + ").");
        }
        double valuation = 0;
        if (!shutDown) {
            valuation = Util.round2(Util.parseAmount(valuationText, "Sale valuation"));
            if (valuation < 1000 || valuation > 100000000000.0) {
                throw new InvalidInputException("Sale valuation must be between $1,000 and $100,000,000,000.");
            }
        }
        double totalPaid = 0;
        int holders = 0;
        for (int i = 0; i < investmentCount; i++) {
            Investment inv = investments[i];
            if (!inv.getCampaignId().equals(c.getId()) || !inv.getStatus().equals(Investment.ISSUED)) continue;
            double pay = c.exitPayout(inv, valuation);
            inv.setReceived(inv.getReceived() + pay);
            inv.setStatus(pay > 0 ? Investment.EXITED : Investment.WRITTEN_OFF);
            if (pay > 0) {
                wallets.give(inv.getInvestorUsername(), pay, Transaction.EXIT, c.getId(),
                        c.getCompany() + " sold at " + Util.money(valuation) + " valuation");
            } else {
                wallets.record(inv.getInvestorUsername(), Transaction.EXIT, 0, c.getId(), c.getCompany() + " shut down: written off");
            }
            totalPaid += pay;
            holders++;
        }
        c.setStatus(shutDown ? Campaign.SHUT_DOWN : Campaign.EXITED);
        c.setExitValuation(valuation);
        c.setExitDate(PlatformClock.todayText());
        if (market != null) market.cancelAllFor(c.getId(), shutDown ? "company shut down" : "company sold");
        if (shutDown) return c.getCompany() + " shut down: " + holders + " holdings written off.";
        return c.getCompany() + " sold at " + Util.money(valuation) + ": " + Util.money(totalPaid) + " paid to " + holders + " holdings.";
    }

    /** Every ACTIVE investment is refunded and the money goes back to Available. */
    public void refundAll(Campaign c, String reason) {
        for (int i = 0; i < investmentCount; i++) {
            Investment inv = investments[i];
            if (inv.getCampaignId().equals(c.getId()) && inv.getStatus().equals(Investment.ACTIVE)) {
                inv.setStatus(Investment.REFUNDED);
                wallets.give(inv.getInvestorUsername(), inv.getAmount(), Transaction.REFUND, c.getId(), reason);
            }
        }
    }

    /** Tier 3: one month of revenue share repayments for a FUNDED revenue share campaign. */
    public String payMonth(String campaignId, String revenueText) throws InvalidInputException, CampaignStateException {
        Campaign c = campaigns.findOrThrow(campaignId);
        if (!(c instanceof RevenueShareCampaign) || !c.getStatus().equals(Campaign.FUNDED)) {
            throw new CampaignStateException("Repayments only apply to FUNDED revenue share campaigns.");
        }
        double revenue = Util.parseAmount(revenueText, "Monthly revenue");
        if (revenue < 0) throw new InvalidInputException("Monthly revenue cannot be negative.");
        RevenueShareCampaign rs = (RevenueShareCampaign) c;
        double total = 0;
        for (int i = 0; i < investmentCount; i++) {
            Investment inv = investments[i];
            if (inv.getCampaignId().equals(c.getId()) && inv.getStatus().equals(Investment.ISSUED)) {
                double pay = rs.monthlyPayment(inv, revenue);
                if (pay > 0) {
                    inv.setReceived(inv.getReceived() + pay);
                    wallets.give(inv.getInvestorUsername(), pay, Transaction.PAYOUT, c.getId(),
                            "Revenue share: " + rs.describeHolding(inv));
                    total += pay;
                }
            }
        }
        return "Paid " + Util.money(total) + " to investors from revenue of " + Util.money(revenue) + ".";
    }

    // =====================================================================
    //  Totals
    // =====================================================================

    /** Recounts raised, total units and number of holders from the investments that still hold units. */
    public void recalculate(Campaign c) {
        double raised = 0;
        double units = 0;
        String[] seen = new String[investmentCount];
        int people = 0;
        for (int i = 0; i < investmentCount; i++) {
            Investment inv = investments[i];
            if (!inv.getCampaignId().equals(c.getId())) continue;
            String st = inv.getStatus();
            if (!st.equals(Investment.ACTIVE) && !st.equals(Investment.ISSUED)
                    && !st.equals(Investment.EXITED) && !st.equals(Investment.WRITTEN_OFF)) continue;
            raised += inv.getAmount();
            units += inv.getUnits();
            boolean already = false;
            for (int k = 0; k < people; k++) {
                if (seen[k].equalsIgnoreCase(inv.getInvestorUsername())) already = true;
            }
            if (!already) {
                seen[people] = inv.getInvestorUsername();
                people++;
            }
        }
        c.setRaised(raised);
        c.setTotalUnits(units);
        c.setInvestorCount(people);
    }

    /** ACTIVE + ISSUED amounts invested by this user in the last 12 months (retail limit). */
    public double investedLast12Months(String username) {
        LocalDate yearAgo = PlatformClock.today().minusMonths(12);
        double total = 0;
        for (int i = 0; i < investmentCount; i++) {
            Investment inv = investments[i];
            boolean counts = inv.getStatus().equals(Investment.ACTIVE) || inv.getStatus().equals(Investment.ISSUED);
            if (counts && inv.getInvestorUsername().equalsIgnoreCase(username)
                    && LocalDate.parse(inv.getDate()).isAfter(yearAgo)) {
                total += inv.getAmount();
            }
        }
        return Util.round2(total);
    }

    private double investedIn(String username, String campaignId) {
        double total = 0;
        for (int i = 0; i < investmentCount; i++) {
            Investment inv = investments[i];
            boolean counts = inv.getStatus().equals(Investment.ACTIVE) || inv.getStatus().equals(Investment.ISSUED);
            if (counts && inv.getInvestorUsername().equalsIgnoreCase(username) && inv.getCampaignId().equals(campaignId)) {
                total += inv.getAmount();
            }
        }
        return total;
    }

    public boolean hasInvested(String username, String campaignId) {
        return investedIn(username, campaignId) > 0;
    }

    /** Money waiting in escrow (ACTIVE investments). */
    public double getHeldTotal(String username) {
        return sumByStatus(username, Investment.ACTIVE);
    }

    /** Money in funded campaigns (ISSUED investments). */
    public double getInvestedTotal(String username) {
        return sumByStatus(username, Investment.ISSUED);
    }

    private double sumByStatus(String username, String status) {
        double total = 0;
        for (int i = 0; i < investmentCount; i++) {
            Investment inv = investments[i];
            if (inv.getInvestorUsername().equalsIgnoreCase(username) && inv.getStatus().equals(status)) {
                total += inv.getAmount();
            }
        }
        return Util.round2(total);
    }

    /** All of one investor's investments, newest first. */
    public Investment[] getHoldings(String username) {
        Investment[] result = new Investment[investmentCount];
        int n = 0;
        for (int i = investmentCount - 1; i >= 0; i--) {
            if (investments[i].getInvestorUsername().equalsIgnoreCase(username)) {
                result[n] = investments[i];
                n++;
            }
        }
        return shrink(result, n);
    }

    /** ACTIVE, ISSUED and EXITED holdings in one campaign (for the cap table). */
    public Investment[] getForCampaign(String campaignId) {
        Investment[] result = new Investment[investmentCount];
        int n = 0;
        for (int i = 0; i < investmentCount; i++) {
            Investment inv = investments[i];
            boolean counts = inv.getStatus().equals(Investment.ACTIVE) || inv.getStatus().equals(Investment.ISSUED)
                    || inv.getStatus().equals(Investment.EXITED) || inv.getStatus().equals(Investment.WRITTEN_OFF);
            if (counts && inv.getCampaignId().equals(campaignId)) {
                result[n] = inv;
                n++;
            }
        }
        return shrink(result, n);
    }

    private Investment[] shrink(Investment[] items, int n) {
        Investment[] exact = new Investment[n];
        for (int i = 0; i < n; i++) exact[i] = items[i];
        return exact;
    }

    public Investment find(String id) {
        for (int i = 0; i < investmentCount; i++) {
            if (investments[i].getId().equalsIgnoreCase(id)) return investments[i];
        }
        return null;
    }

    /** A holding bought from another investor on the secondary market (already ISSUED). */
    public Investment addHolding(String username, String campaignId, double cost, double units, String origin) {
        Investment inv = new Investment(Util.nextId("I", nextNumber), username, campaignId, Util.round2(cost),
                PlatformClock.todayText(), Investment.ISSUED, units, 0);
        inv.setOrigin(origin);
        addInvestment(inv);
        return inv;
    }

    /** After a resale: recount shares and holders but keep what the campaign raised. */
    public void recountHolders(Campaign c) {
        double raised = c.getRaised();
        recalculate(c);
        c.setRaised(raised);
    }

    /** Adds an investment (also used by FileManager) and keeps the next id above every id seen. */
    public void addInvestment(Investment inv) {
        if (investmentCount == investments.length) {
            Investment[] bigger = new Investment[investments.length * 2];
            for (int i = 0; i < investmentCount; i++) bigger[i] = investments[i];
            investments = bigger;
        }
        investments[investmentCount] = inv;
        investmentCount++;
        try {
            int number = Integer.parseInt(inv.getId().substring(1));
            if (number >= nextNumber) nextNumber = number + 1;
        } catch (NumberFormatException e) {
            // ids that are not I + number do not affect the counter
        }
    }

    public int getInvestmentCount() { return investmentCount; }
    public Investment getInvestment(int i) { return investments[i]; }
}
