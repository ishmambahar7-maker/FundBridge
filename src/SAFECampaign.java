/**
 * SAFE (Simple Agreement for Future Equity): the investor gets shares at the next
 * funding round, priced at the valuation cap or the round's price, whichever is lower.
 */
public class SAFECampaign extends Campaign {
    // Next-round valuations for the invest dialog's scenarios, as multiples of the valuation cap
    public static final double[] SCENARIO_MULTIPLES = {0.5, 1, 2, 5};
    public static final String[] SCENARIO_HEADINGS = {
        "If the next round values the company at", "You convert at", "Your ownership (before dilution)",
        "Your stake would be worth", "Result"
    };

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
        return "SAFE · " + Util.wholeMoney(valuationCap) + " cap";
    }

    @Override
    public String describeHolding(Investment inv) {
        return "SAFE · " + Util.wholeMoney(valuationCap) + " cap · not converted yet";
    }

    /** Ownership % if the next round happens at roundValuation. Lower of cap or round price is used. */
    public double scenarioOwnership(double amount, double roundValuation) {
        double priceBasis = Math.min(valuationCap, roundValuation);
        return amount / priceBasis * 100;
    }

    /**
     * The scenario table for the invest dialog: one row per next-round valuation
     * (0.5x, 1x, 2x and 5x the cap) plus a final "never converts" row. 5 columns per row:
     * round valuation, conversion valuation, ownership, stake value, result.
     */
    public String[][] scenarioRows(double amount) {
        String[][] rows = new String[SCENARIO_MULTIPLES.length + 1][5];
        for (int i = 0; i < SCENARIO_MULTIPLES.length; i++) {
            double round = valuationCap * SCENARIO_MULTIPLES[i];
            double conversion = Math.min(round, valuationCap);
            double ownership = amount / conversion;            // a fraction, e.g. 0.0065
            double stake = Util.round2(ownership * round);
            String result;
            if (round <= valuationCap) {
                result = "Break even";                          // stake value equals the amount
            } else {
                double times = Math.round(round / valuationCap * 10) / 10.0;
                result = times + "x your money";
            }
            rows[i][0] = Util.shortMoney(round);
            rows[i][1] = Util.shortMoney(conversion);
            rows[i][2] = String.format("%.3f%%", ownership * 100);
            rows[i][3] = Util.wholeMoney(stake);
            rows[i][4] = result;
        }
        int last = SCENARIO_MULTIPLES.length;
        rows[last][0] = "No next round, or the company fails";
        rows[last][1] = "Never converts";
        rows[last][2] = "-";
        rows[last][3] = "Likely $0";
        rows[last][4] = "Loss";
        return rows;
    }

    /** The plain-English line shown above the table. */
    public String scenarioIntro(double amount) {
        return "You're investing " + Util.wholeMoney(amount) + " as a SAFE with a " + Util.wholeMoney(valuationCap)
                + " cap. You get no shares now. Your money turns into shares at the company's next funding round, "
                + "at the cap or the round's valuation, whichever is lower. You only make money if that round values "
                + "the company above " + Util.wholeMoney(valuationCap) + ".";
    }

    public static final String SCENARIO_NOTE =
            "Before dilution. New shares created at the round will make your final percentage a bit lower.";

    /** The same scenarios as text, one per line, for the Explain This Deal AI prompt. */
    public String describeScenarios(double amount) {
        String[][] rows = scenarioRows(amount);
        String text = scenarioIntro(amount) + "\nScenarios calculated by the platform:\n";
        for (int i = 0; i < rows.length - 1; i++) {
            text += "- " + SCENARIO_HEADINGS[0] + " " + rows[i][0] + ": " + SCENARIO_HEADINGS[1].toLowerCase() + " " + rows[i][1]
                    + "; " + SCENARIO_HEADINGS[2].toLowerCase() + " " + rows[i][2] + "; " + SCENARIO_HEADINGS[3].toLowerCase()
                    + " " + rows[i][3] + "; result: " + rows[i][4] + "\n";
        }
        text += "- No next round, or the company fails: never converts, likely $0, Loss\n";
        text += SCENARIO_NOTE;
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
