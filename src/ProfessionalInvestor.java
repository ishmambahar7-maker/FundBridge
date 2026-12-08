/** An experienced investor: no investment limits apart from wallet balance and campaign maximum. */
public class ProfessionalInvestor extends Investor {

    public ProfessionalInvestor(String username, String password, String fullName, double annualIncome) {
        super(username, password, fullName, annualIncome);
    }

    @Override
    public double getYearlyLimit() {
        return Double.MAX_VALUE;
    }

    @Override
    public double getMaxPerCampaign(Campaign c) {
        return Double.MAX_VALUE;
    }

    @Override
    public String getTypeLabel() {
        return "Professional investor";
    }

    @Override
    public String getFileCode() {
        return "PROFESSIONAL";
    }
}
