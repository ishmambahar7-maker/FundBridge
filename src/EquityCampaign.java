/**
 * Equity: investors buy whole shares now.
 * Price per share = pre-money valuation / existing shares.
 */
public class EquityCampaign extends Campaign {
    private double preMoneyValuation;
    private long existingShares;

    public EquityCampaign(String id, String founderUsername) {
        super(id, founderUsername);
    }

    public double getPricePerShare() {
        if (existingShares <= 0) return 0;
        return preMoneyValuation / existingShares;
    }

    @Override
    public String getType() {
        return "EQUITY";
    }

    /** Whole shares only, rounded down. */
    @Override
    public double calculateUnits(double amount) {
        double price = getPricePerShare();
        if (price <= 0) return 0;
        return (long) (amount / price);   // casting to long drops the decimals (W02 casting)
    }

    /** Only the exact cost of the whole shares is charged. */
    @Override
    public double calculateCost(double amount) {
        return Util.round2(calculateUnits(amount) * getPricePerShare());
    }

    @Override
    public String describeTerms() {
        return "Equity · " + Util.money(preMoneyValuation) + " pre-money valuation · "
                + Util.money(getPricePerShare()) + " per share";
    }

    /** Ownership after funding = shares / (existing + all new shares). */
    public double getOwnershipPercent(double shares) {
        double total = existingShares + getTotalUnits();
        if (total <= 0) return 0;
        return shares / total * 100;
    }

    @Override
    public String describeHolding(Investment inv) {
        String text = String.format("%,.0f shares", inv.getUnits());
        if (inv.getStatus().equals(Investment.ISSUED) || inv.getStatus().equals(Investment.ACTIVE)) {
            text += String.format(" · %.4f%% ownership", getOwnershipPercent(inv.getUnits()));
            if (inv.getStatus().equals(Investment.ACTIVE)) text += " if funded";
        }
        return text;
    }

    /** Shares x the price per share at exit (the buyer pays for every share, old and new). */
    @Override
    public double exitPayout(Investment inv, double exitValuation) {
        double totalShares = existingShares + getTotalUnits();
        if (totalShares <= 0) return 0;
        return Util.round2(inv.getUnits() * exitValuation / totalShares);
    }

    /** Price of one share at an exit valuation (shown in the wallet). */
    public double exitPricePerShare(double exitValuation) {
        double totalShares = existingShares + getTotalUnits();
        if (totalShares <= 0) return 0;
        return exitValuation / totalShares;
    }

    @Override
    public double getValuation() {
        return preMoneyValuation;
    }

    @Override
    public double getTerm1() { return preMoneyValuation; }

    @Override
    public double getTerm2() { return existingShares; }

    public double getPreMoneyValuation() { return preMoneyValuation; }
    public void setPreMoneyValuation(double v) { this.preMoneyValuation = v; }
    public long getExistingShares() { return existingShares; }
    public void setExistingShares(long n) { this.existingShares = n; }
}
