/** An ordinary investor: may invest at most 10% of declared annual income per 12 months. */
public class RetailInvestor extends Investor {
    public static final double INCOME_LIMIT_RATE = 0.10;

    public RetailInvestor(String username, String password, String fullName, double annualIncome) {
        super(username, password, fullName, annualIncome);
    }

    @Override
    public double getYearlyLimit() {
        return getAnnualIncome() * INCOME_LIMIT_RATE;
    }

    @Override
    public double getMaxPerCampaign(Campaign c) {
        // A retail investor can never put more into one campaign than their whole yearly limit.
        return getYearlyLimit();
    }

    @Override
    public String getTypeLabel() {
        return "Retail investor";
    }

    @Override
    public String getFileCode() {
        return "RETAIL";
    }
}
