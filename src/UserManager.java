/**
 * Holds every account and every accepted legal text.
 * Register, log in, find, suspend and verify users. Plain arrays + counters only.
 */
public class UserManager {
    public static final String ADMIN_USERNAME = "admin";
    public static final String ADMIN_PASSWORD = "admin123";
    public static final double MAX_INCOME = 100000000;

    private User[] users = new User[50];
    private int userCount = 0;

    private Agreement[] agreements = new Agreement[200];
    private int agreementCount = 0;

    // ================= Register and log in =================

    /**
     * Creates a Founder or Investor account. The platform terms must be accepted.
     * investorType is RETAIL or PROFESSIONAL and incomeText is only used for investors.
     */
    public User register(String role, String username, String password, String fullName,
                         String investorType, String incomeText, boolean termsAccepted)
            throws InvalidInputException {
        username = Util.clean(username);
        fullName = Util.clean(fullName);
        password = Util.clean(password);
        role = Util.clean(role).toUpperCase();

        if (!termsAccepted) {
            throw new InvalidInputException("You must accept the platform terms to register.");
        }
        checkUsername(username);
        if (password.length() < 6) {
            throw new InvalidInputException("Password must be at least 6 characters.");
        }
        if (fullName.length() < 3) {
            throw new InvalidInputException("Full name must be at least 3 characters.");
        }

        User user;
        if (role.equals("FOUNDER")) {
            user = new Founder(username, password, fullName);
        } else if (role.equals("INVESTOR")) {
            double income = Util.parseAmount(incomeText, "Annual income");
            if (income < 0 || income > MAX_INCOME) {
                throw new InvalidInputException("Annual income must be between $0 and $100,000,000.");
            }
            String type = Util.clean(investorType).toUpperCase();
            if (type.equals("RETAIL")) {
                user = new RetailInvestor(username, password, fullName, income);
            } else if (type.equals("PROFESSIONAL")) {
                user = new ProfessionalInvestor(username, password, fullName, income);
            } else {
                throw new InvalidInputException("Choose Retail or Professional as the investor type.");
            }
        } else {
            throw new InvalidInputException("Choose Founder or Investor as the account type.");
        }

        addUser(user);
        recordAgreement(username, LegalTexts.PLATFORM_TERMS_NAME);
        return user;
    }

    /** 3 to 20 letters or digits, and not already taken (case ignored). */
    private void checkUsername(String username) throws InvalidInputException {
        if (username.length() < 3 || username.length() > 20) {
            throw new InvalidInputException("Username must be 3 to 20 characters.");
        }
        for (int i = 0; i < username.length(); i++) {
            if (!Character.isLetterOrDigit(username.charAt(i))) {
                throw new InvalidInputException("Username can only contain letters and digits.");
            }
        }
        if (find(username) != null) {
            throw new InvalidInputException("The username \"" + username + "\" is already taken.");
        }
    }

    /** Returns the user, or throws if the details are wrong or the account is suspended. */
    public User login(String username, String password) throws AuthenticationException {
        User user = find(Util.clean(username));
        if (user == null || !user.checkPassword(password)) {
            throw new AuthenticationException("Wrong username or password.");
        }
        if (!user.isActive()) {
            throw new AuthenticationException("This account is suspended. Contact the FundBridge admin.");
        }
        return user;
    }

    // ================= Find and manage =================

    /** Finds a user by username (case ignored), or returns null. */
    public User find(String username) {
        for (int i = 0; i < userCount; i++) {
            if (users[i].getUsername().equalsIgnoreCase(username)) return users[i];
        }
        return null;
    }

    public Investor findInvestor(String username) {
        User user = find(username);
        if (user instanceof Investor) return (Investor) user;
        return null;
    }

    public void setActive(String username, boolean active) throws InvalidInputException {
        User user = find(username);
        if (user == null) throw new InvalidInputException("No user called " + username + ".");
        if (user instanceof Admin) throw new InvalidInputException("The admin account cannot be suspended.");
        user.setActive(active);
    }

    /** NONE, IDENTITY or BUSINESS. */
    public void setVerification(String username, String level) throws InvalidInputException {
        User user = find(username);
        if (user == null) throw new InvalidInputException("No user called " + username + ".");
        if (!level.equals("NONE") && !level.equals("IDENTITY") && !level.equals("BUSINESS")) {
            throw new InvalidInputException("Verification level must be NONE, IDENTITY or BUSINESS.");
        }
        user.setVerificationLevel(level);
    }

    /** Makes sure one admin account exists from the very first run. */
    public void ensureAdmin() {
        for (int i = 0; i < userCount; i++) {
            if (users[i] instanceof Admin) return;
        }
        addUser(new Admin(ADMIN_USERNAME, ADMIN_PASSWORD, "Platform Admin"));
    }

    /** Adds a user, making the array bigger first if it is full. Also used by FileManager. */
    public void addUser(User user) {
        if (userCount == users.length) {
            User[] bigger = new User[users.length * 2];
            for (int i = 0; i < userCount; i++) bigger[i] = users[i];
            users = bigger;
        }
        users[userCount] = user;
        userCount++;
    }

    public int getUserCount() { return userCount; }
    public User getUser(int i) { return users[i]; }

    public int countRole(String role) {
        int n = 0;
        for (int i = 0; i < userCount; i++) {
            if (users[i].getRole().equals(role)) n++;
        }
        return n;
    }

    // ================= Agreements (legal acceptances) =================

    /** Saves that a user accepted a legal text, with the version and a timestamp. */
    public void recordAgreement(String username, String textName) {
        addAgreement(new Agreement(username, textName, LegalTexts.VERSION, PlatformClock.timestamp()));
    }

    public void addAgreement(Agreement a) {
        if (agreementCount == agreements.length) {
            Agreement[] bigger = new Agreement[agreements.length * 2];
            for (int i = 0; i < agreementCount; i++) bigger[i] = agreements[i];
            agreements = bigger;
        }
        agreements[agreementCount] = a;
        agreementCount++;
    }

    public int getAgreementCount() { return agreementCount; }
    public Agreement getAgreement(int i) { return agreements[i]; }
}
