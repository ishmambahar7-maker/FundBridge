/**
 * SAFE (Simple Agreement for Future Equity): the investor gets shares at the next
 * funding round, priced at the valuation cap or the round's price, whichever is lower.
 */
public class SAFECampaign extends Campaign {
    // Next-round valuations Java uses to build scenarios for the "Explain This Deal" AI feature
    public static final double[] SCENARIO_ROUNDS = {1000000, 2000000, 5000000, 10000000};

    private double valuationCap;

    public SAFECampaign(String id, String founderUsername) {
        super(id, founderUsername);
    }

    @Override
    public String getType() {
        return "SAFE";
    }

    /** A SAFE takes the exact amount typed; the "units" are dollars invested. */
    @Override
    public double calculateUnits(double amount) {
        return Util.round2(amount);
    }

    @Override
    public double calculateCost(double amount) {
        return Util.round2(amount);
    }

    @Override
    public String describeTerms() {
        return "SAFE · " + Util.money(valuationCap) + " cap · converts at the next funding round";
    }

    @Override
    public String describeHolding(Investment inv) {
        return Util.money(inv.getAmount()) + " SAFE at " + Util.money(valuationCap) + " cap";
    }

    /** Ownership % if the next round happens at roundValuation. Lower of cap or round price is used. */
    public double scenarioOwnership(double amount, double roundValuation) {
        double priceBasis = Math.min(valuationCap, roundValuation);
        return amount / priceBasis * 100;
    }

    /** One line per scenario, calculated by Java so the AI only has to explain them. */
    public String describeScenarios(double amount) {
        String text = "";
        for (int i = 0; i < SCENARIO_ROUNDS.length; i++) {
            double round = SCENARIO_ROUNDS[i];
            double basis = Math.min(valuationCap, round);
            text += "If the next round values the company at " + Util.money(round)
                    + ": converts at " + Util.money(basis) + " valuation, about "
                    + String.format("%.4f", scenarioOwnership(amount, round)) + "% ownership\n";
        }
        text += "If there is never another funding round or the company fails: the SAFE may never convert and the money can be lost.";
        return text;
    }

    /**
     * Sold before the SAFE converted: the holder gets the larger of their money back or
     * what they would own at the cap. If the company shut down, there is nothing left (0).
     */
    @Override
    public double exitPayout(Investment inv, double exitValuation) {
        if (exitValuation <= 0) return 0;
        double atCap = inv.getAmount() / valuationCap * exitValuation;
        return Util.round2(Math.max(inv.getAmount(), atCap));
    }

    @Override
    public double getValuation() {
        return valuationCap;
    }

    @Override
    public double getTerm1() { return valuationCap; }

    @Override
    public double getTerm2() { return 0; }

    public double getValuationCap() { return valuationCap; }
    public void setValuationCap(double v) { this.valuationCap = v; }
}
