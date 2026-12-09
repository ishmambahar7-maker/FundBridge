/**
 * Revenue share (companies earning revenue only): investors share a percentage of
 * monthly revenue until each has been repaid amount x multiple. No valuation.
 */
public class RevenueShareCampaign extends Campaign {
    private double sharePercent;   // 1 to 10 (% of monthly revenue for all investors together)
    private double multiple;       // 1.2 to 2.0

    public RevenueShareCampaign(String id, String founderUsername) {
        super(id, founderUsername);
    }

    @Override
    public String getType() {
        return "REVENUE_SHARE";
    }

    /** Units = the most this investment will ever be repaid (the cap). */
    @Override
    public double calculateUnits(double amount) {
        return Util.round2(amount * multiple);
    }

    @Override
    public double calculateCost(double amount) {
        return Util.round2(amount);
    }

    @Override
    public String describeTerms() {
        return "Revenue share · " + Util.trimNumber(sharePercent) + "% of monthly revenue · repaid up to "
                + Util.trimNumber(multiple) + "x";
    }

    @Override
    public String describeHolding(Investment inv) {
        return Util.money(inv.getReceived()) + " of " + Util.money(inv.getUnits()) + " received";
    }

    /**
     * This investor's payment for one month: their slice of the shared pool,
     * capped so they are never paid more than they are still owed.
     */
    public double monthlyPayment(Investment inv, double monthRevenue) {
        if (getRaised() <= 0) return 0;
        double pool = monthRevenue * sharePercent / 100;
        double slice = pool * (inv.getAmount() / getRaised());
        double stillOwed = inv.getUnits() - inv.getReceived();
        return Util.round2(Math.min(slice, stillOwed));
    }

    /** Sold: whatever is still owed up to the cap is repaid. Shut down: nothing more is paid. */
    @Override
    public double exitPayout(Investment inv, double exitValuation) {
        if (exitValuation <= 0) return 0;
        return Util.round2(Math.max(0, inv.getUnits() - inv.getReceived()));
    }

    @Override
    public double getValuation() {
        return 0;
    }

    @Override
    public double getTerm1() { return sharePercent; }

    @Override
    public double getTerm2() { return multiple; }

    public double getSharePercent() { return sharePercent; }
    public void setSharePercent(double p) { this.sharePercent = p; }
    public double getMultiple() { return multiple; }
    public void setMultiple(double m) { this.multiple = m; }
}
