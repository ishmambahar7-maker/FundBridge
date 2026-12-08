/**
 * Base class for every account on FundBridge.
 * Founder, Investor and Admin all extend this class and override getRole().
 */
public abstract class User {
    private String username;
    private String password;
    private String fullName;
    private boolean active;
    // NONE, IDENTITY or BUSINESS (verification badge shown on campaign cards)
    private String verificationLevel;

    public User(String username, String password, String fullName) {
        this.username = username;
        this.password = password;
        this.fullName = fullName;
        this.active = true;
        this.verificationLevel = "NONE";
    }

    /** FOUNDER, INVESTOR or ADMIN. Login uses this to pick the dashboard. */
    public abstract String getRole();

    /** The first field of a line in users.txt. Retail and Professional investors override this. */
    public String getFileCode() {
        return getRole();
    }

    /** Annual income is only meaningful for investors; everyone else saves 0. */
    public double getAnnualIncome() {
        return 0;
    }

    public boolean checkPassword(String attempt) {
        return password.equals(attempt);
    }

    public String getUsername() { return username; }
    public String getPassword() { return password; }
    public String getFullName() { return fullName; }
    public boolean isActive() { return active; }
    public String getVerificationLevel() { return verificationLevel; }

    public void setActive(boolean active) { this.active = active; }
    public void setVerificationLevel(String level) { this.verificationLevel = level; }

    /** One line of users.txt: role|username|password|fullName|active|verification|annualIncome */
    public String toFileLine() {
        return getFileCode() + "|" + username + "|" + password + "|" + fullName + "|" + active + "|"
                + verificationLevel + "|" + Util.money2(getAnnualIncome());
    }
}
