/**
 * Works out the analytical wallet for one investor: what each holding is worth, how much of
 * each company they own, and totals and breakdowns for the whole portfolio.
 *
 * How each holding is valued (current value):
 * - ACTIVE (in escrow): the money paid, since it is refunded if the campaign fails
 * - Equity, ISSUED: shares x the latest price (last secondary-market trade, else the campaign price)
 * - SAFE, ISSUED: the money paid (there is no price until it converts)
 * - Revenue share, ISSUED: the part of the money paid not yet repaid
 * - EXITED, WRITTEN_OFF, SOLD: 0 (everything has been paid out, or lost)
 */
public class Portfolio {
    private HoldingStats[] holdings;
    private int count;

    // ----- totals -----
    private double totalPutIn;       // all money ever put into startups (including shares later sold)
    private double cashReturned;     // repayments + exit payouts + money from selling shares
    private double currentValue;
    private double netGain;
    private double realisedGain;     // gains or losses already turned into cash
    private double unrealisedGain;   // paper gains or losses on holdings still owned

    // ----- breakdowns of current value: parallel arrays name[i] -> value[i] -----
    private String[] typeNames = {"EQUITY", "SAFE", "REVENUE_SHARE"};
    private double[] typeValues = new double[3];
    private String[] sectorNames = new String[20];
    private double[] sectorValues = new double[20];
    private int sectorCount = 0;

    public Portfolio(String username, CampaignManager campaigns, InvestmentManager investments, MarketManager market) {
        Investment[] list = investments.getHoldings(username);
        holdings = new HoldingStats[list.length];
        count = 0;

        for (int i = 0; i < list.length; i++) {
            Investment inv = list[i];
            String st = inv.getStatus();
            if (st.equals(Investment.CANCELLED) || st.equals(Investment.REFUNDED)) continue;   // money came straight back
            Campaign c = campaigns.find(inv.getCampaignId());
            if (c == null) continue;
            HoldingStats h = analyse(inv, c, market);
            holdings[count] = h;
            count++;

            totalPutIn += h.cost;
            cashReturned += h.cashReturned;
            currentValue += h.currentValue;
            boolean finished = st.equals(Investment.EXITED) || st.equals(Investment.WRITTEN_OFF);
            if (finished) realisedGain += h.gain;
            else if (st.equals(Investment.ISSUED) || st.equals(Investment.ACTIVE)) unrealisedGain += h.gain;

            addToBreakdowns(c, h.currentValue);
        }

        // shares already sold on the secondary market: what was paid for them, and what they sold for
        if (market != null) {
            double soldFor = market.getSaleProceeds(username);
            double saleGain = market.getRealisedGain(username);
            totalPutIn += soldFor - saleGain;   // cost basis of the sold shares
            cashReturned += soldFor;
            realisedGain += saleGain;
        }
        netGain = cashReturned + currentValue - totalPutIn;
    }

    /** The numbers for one holding, depending on its deal type. */
    private HoldingStats analyse(Investment inv, Campaign c, MarketManager market) {
        HoldingStats h = new HoldingStats();
        h.investment = inv;
        h.campaign = c;
        h.cost = inv.getAmount();
        h.cashReturned = inv.getReceived();
        String st = inv.getStatus();
        boolean stillHeld = st.equals(Investment.ISSUED) || st.equals(Investment.ACTIVE);

        if (c instanceof EquityCampaign) {
            EquityCampaign eq = (EquityCampaign) c;
            h.shares = inv.getUnits();
            h.ownershipPercent = eq.getOwnershipPercent(inv.getUnits());
            h.pricePaid = inv.getUnits() > 0 ? inv.getAmount() / inv.getUnits() : 0;
            if (c.getStatus().equals(Campaign.EXITED)) h.currentPrice = eq.exitPricePerShare(c.getExitValuation());
            else if (c.getStatus().equals(Campaign.SHUT_DOWN)) h.currentPrice = 0;
            else if (c.getStatus().equals(Campaign.FUNDED) && market != null) h.currentPrice = market.getLastPrice(eq);
            else h.currentPrice = eq.getPricePerShare();
            h.currentValue = stillHeld ? Util.round2(h.shares * h.currentPrice) : 0;
        } else if (c instanceof SAFECampaign) {
            SAFECampaign safe = (SAFECampaign) c;
            h.safeCap = safe.getValuationCap();
            h.ownershipAtCap = safe.scenarioOwnership(inv.getAmount(), safe.getValuationCap());
            h.currentValue = stillHeld ? inv.getAmount() : 0;
        } else if (c instanceof RevenueShareCampaign) {
            RevenueShareCampaign rs = (RevenueShareCampaign) c;
            h.repaymentCap = inv.getUnits();
            h.stillOwed = stillHeld ? Util.round2(Math.max(0, inv.getUnits() - inv.getReceived())) : 0;
            h.repaidPercent = inv.getUnits() > 0 ? inv.getReceived() / inv.getUnits() * 100 : 0;
            double raised = c.getRaised() > 0 ? c.getRaised() : c.getMinTarget();
            h.revenuePoolPercent = inv.getAmount() / raised * rs.getSharePercent();
            h.estimatedMonthly = Util.round2(c.getAverageRevenue() * h.revenuePoolPercent / 100);
            h.currentValue = stillHeld ? Util.round2(Math.max(0, inv.getAmount() - inv.getReceived())) : 0;
        }
        h.gain = Util.round2(h.cashReturned + h.currentValue - h.cost);
        h.gainPercent = h.cost > 0 ? h.gain / h.cost * 100 : 0;
        return h;
    }

    private void addToBreakdowns(Campaign c, double value) {
        for (int i = 0; i < typeNames.length; i++) {
            if (typeNames[i].equals(c.getType())) typeValues[i] += value;
        }
        for (int i = 0; i < sectorCount; i++) {
            if (sectorNames[i].equals(c.getSector())) {
                sectorValues[i] += value;
                return;
            }
        }
        if (sectorCount < sectorNames.length) {
            sectorNames[sectorCount] = c.getSector();
            sectorValues[sectorCount] = value;
            sectorCount++;
        }
    }

    public int getCount() { return count; }
    public HoldingStats getHolding(int i) { return holdings[i]; }
    public double getTotalPutIn() { return Util.round2(totalPutIn); }
    public double getCashReturned() { return Util.round2(cashReturned); }
    public double getCurrentValue() { return Util.round2(currentValue); }
    public double getNetGain() { return Util.round2(netGain); }
    public double getNetGainPercent() { return totalPutIn > 0 ? netGain / totalPutIn * 100 : 0; }
    public double getRealisedGain() { return Util.round2(realisedGain); }
    public double getUnrealisedGain() { return Util.round2(unrealisedGain); }
    public int getTypeCount() { return typeNames.length; }
    public String getTypeName(int i) { return typeNames[i]; }
    public double getTypeValue(int i) { return Util.round2(typeValues[i]); }
    public int getSectorCount() { return sectorCount; }
    public String getSectorName(int i) { return sectorNames[i]; }
    public double getSectorValue(int i) { return Util.round2(sectorValues[i]); }
}
