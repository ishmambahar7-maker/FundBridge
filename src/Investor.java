/**
 * Shared data for both kinds of investor.
 * RetailInvestor and ProfessionalInvestor decide their own limits (polymorphism).
 */
public abstract class Investor extends User {
    private double annualIncome;

    public Investor(String username, String password, String fullName, double annualIncome) {
        super(username, password, fullName);
        this.annualIncome = annualIncome;
    }

    @Override
    public String getRole() {
        return "INVESTOR";
    }

    @Override
    public double getAnnualIncome() {
        return annualIncome;
    }

    /** Most this investor may put into startups in any 12-month window. */
    public abstract double getYearlyLimit();

    /** Most this investor may put into one campaign. */
    public abstract double getMaxPerCampaign(Campaign c);

    /** "Retail investor" or "Professional investor", shown in the GUI. */
    public abstract String getTypeLabel();
}
