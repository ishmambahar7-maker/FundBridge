import java.time.LocalDate;

/**
 * Automatic checks on the 5-step listing application.
 * 1. checkStep: the rules a founder must pass before moving on (errors per field).
 * 2. getFlags: consistency warnings and red-flag phrases for the admin (never block).
 */
public class ListingValidator {

    // ----- Limits from the Business rules section of the spec -----
    public static final double MIN_TARGET_LOW = 1000;
    public static final double MIN_TARGET_HIGH = 1000000;
    public static final double MAX_TIMES_MIN = 3;
    public static final double VALUATION_LOW = 100000;
    public static final double VALUATION_HIGH = 50000000;
    public static final double MAX_SHARE_OF_VALUATION = 0.25;
    public static final double MIN_INVESTMENT_LOW = 10;
    public static final double MIN_INVESTMENT_RATE = 0.10;
    public static final int DURATION_LOW = 7;
    public static final int DURATION_HIGH = 90;
    public static final double REV_SHARE_LOW = 1;
    public static final double REV_SHARE_HIGH = 10;
    public static final double MULTIPLE_LOW = 1.2;
    public static final double MULTIPLE_HIGH = 2.0;

    public static final int TAGLINE_MAX = 100;
    public static final int PROBLEM_MIN = 150;
    public static final int RISK_MIN = 20;

    // ----- Admin warnings -----
    public static final double HIGH_VALUATION_NO_REVENUE = 10000000;
    public static final String[] RED_FLAG_PHRASES = {
        "guaranteed", "risk-free", "no risk", "double your money", "100% return"
    };

    public static final String[] STEP_NAMES = {
        "Founders", "Company", "Pitch and traction", "Money and deal", "Risks and declaration"
    };

    // =====================================================================
    //  Step checks
    // =====================================================================

    /**
     * Checks one step (1 to 5) and adds an error for every field that fails.
     * Fields that already have an error (e.g. "abc" typed in a number box) are skipped.
     */
    public static void checkStep(Campaign c, int step, FieldErrors errors) {
        if (step == 1) checkFounders(c, errors);
        else if (step == 2) checkCompany(c, errors);
        else if (step == 3) checkPitch(c, errors);
        else if (step == 4) checkMoney(c, errors);
        else if (step == 5) checkRisks(c, errors);
    }

    /** Pressing Next: throws with every message for that step. */
    public static void requireStep(Campaign c, int step, FieldErrors errors) throws InvalidInputException {
        checkStep(c, step, errors);
        if (errors.hasErrors()) {
            throw new InvalidInputException("Please fix step " + step + " (" + STEP_NAMES[step - 1] + "):\n"
                    + errors.toText());
        }
    }

    /**
     * Submitting: checks all five steps again and returns the first step with a problem,
     * or 0 if everything passes. The page jumps to that step.
     */
    public static int firstFailingStep(Campaign c, FieldErrors errors) {
        for (int step = 1; step <= 5; step++) {
            FieldErrors stepErrors = new FieldErrors();
            checkStep(c, step, stepErrors);
            if (stepErrors.hasErrors()) {
                for (int i = 0; i < stepErrors.getCount(); i++) {
                    errors.add(stepErrors.getField(i), stepErrors.getMessage(i));
                }
                return step;
            }
        }
        return 0;
    }

    // ----- Step 1: Founders -----
    private static void checkFounders(Campaign c, FieldErrors e) {
        if (c.getFounderCount() == 0) {
            e.add("founders", "Add at least one founder.");
        }
        for (int i = 0; i < c.getFounderCount(); i++) {
            int n = i + 1;
            if (c.getFounderName(i).length() < 3) {
                e.add("founders", "Founder " + n + ": enter the full legal name.");
            } else if (Util.isBlank(c.getFounderRole(i))) {
                e.add("founders", "Founder " + n + ": enter their role (e.g. CEO).");
            } else if (!Util.looksLikeLink(c.getFounderLink(i))) {
                e.add("founders", "Founder " + n + ": the profile link must start with http:// or https://");
            }
        }
        if (c.hasPastIssues() && c.getPastIssuesNote().length() < 20) {
            e.add("pastIssuesNote", "You answered Yes: explain the failed company or legal dispute (at least 20 characters).");
        }
    }

    // ----- Step 2: Company -----
    private static void checkCompany(Campaign c, FieldErrors e) {
        if (c.getCompany().length() < 2) {
            e.add("company", "Enter the registered company name.");
        }
        String reg = c.getRegNo();
        if (reg.length() < 4 || reg.length() > 20) {
            e.add("regNo", "Registration number must be 4 to 20 characters.");
        } else {
            for (int i = 0; i < reg.length(); i++) {
                char ch = reg.charAt(i);
                if (!Character.isLetterOrDigit(ch) && ch != '-') {
                    e.add("regNo", "Registration number can only contain letters, digits and -.");
                    break;
                }
            }
        }
        if (c.getCountry().length() < 2) {
            e.add("country", "Enter the country of registration.");
        }
        if (!e.has("regDate")) {
            try {
                Util.parseDate(c.getRegDate(), "Registration date");
            } catch (InvalidInputException ex) {
                e.add("regDate", ex.getMessage());
            }
        }
        if (!Util.looksLikeLink(c.getWebsite())) {
            e.add("website", "Website must be a link starting with http:// or https://");
        }
        if (!isSector(c.getSector())) {
            e.add("sector", "Choose a sector from the list.");
        }
        if (!c.getStage().equals(Campaign.STAGE_PROTOTYPE) && !c.getStage().equals(Campaign.STAGE_REVENUE)) {
            e.add("stage", "Choose Prototype or Earning revenue.");
        }
    }

    // ----- Step 3: Pitch and traction -----
    private static void checkPitch(Campaign c, FieldErrors e) {
        int taglineLength = c.getTagline().length();
        if (taglineLength < 10 || taglineLength > TAGLINE_MAX) {
            e.add("tagline", "Tagline must be 10 to " + TAGLINE_MAX + " characters (now " + taglineLength + ").");
        }
        int problemLength = c.getProblem().length();
        if (problemLength < PROBLEM_MIN) {
            e.add("problem", "Problem and solution must be at least " + PROBLEM_MIN
                    + " characters (now " + problemLength + ").");
        }
        if (!Util.looksLikeLink(c.getProductLink())) {
            e.add("productLink", "Product link (app, site or demo video) must start with http:// or https://");
        }
        if (!e.has("customers") && c.getCustomers() < 0) {
            e.add("customers", "Number of customers or users cannot be negative.");
        }
        if (c.getStage().equals(Campaign.STAGE_REVENUE)) {
            boolean anyRevenue = false;
            for (int m = 0; m < 3; m++) {
                String field = "rev" + (m + 1);
                if (e.has(field)) continue;
                if (c.getRevenue(m) < 0) e.add(field, "Revenue cannot be negative.");
                if (c.getRevenue(m) > 0) anyRevenue = true;
            }
            if (!anyRevenue && !e.has("rev1") && !e.has("rev2") && !e.has("rev3")) {
                e.add("rev3", "An earning-revenue company must show revenue in at least one of the last 3 months.");
            }
            if (!Util.looksLikeLink(c.getEvidenceLink())) {
                e.add("evidenceLink", "Add a link to evidence of your revenue (e.g. a statement or dashboard).");
            }
        }
    }

    // ----- Step 4: Money and deal -----
    private static void checkMoney(Campaign c, FieldErrors e) {
        if (Util.isBlank(c.getRaisedBefore())) {
            e.add("raisedBefore", "Say how much was raised before and from whom (write None if nothing).");
        }
        if (Util.isBlank(c.getDebts())) {
            e.add("debts", "List existing debts (write None if there are none).");
        }

        // Ownership must total exactly 100%
        if (!e.has("owners")) {
            if (c.getOwnerCount() == 0) {
                e.add("owners", "List the current owners and their percentages.");
            } else {
                for (int i = 0; i < c.getOwnerCount(); i++) {
                    if (Util.isBlank(c.getOwnerName(i)) || c.getOwnerPercent(i) <= 0) {
                        e.add("owners", "Each owner needs a name and a percentage above 0.");
                    }
                }
                if (!e.has("owners") && Math.abs(c.getOwnershipTotal() - 100) > 0.01) {
                    e.add("owners", "Ownership must total exactly 100% (now " + Util.trimNumber(c.getOwnershipTotal()) + "%).");
                }
            }
        }

        // Deal type must suit the stage
        String type = c.getType();
        if (type.equals("REVENUE_SHARE") && !c.getStage().equals(Campaign.STAGE_REVENUE)) {
            e.add("dealType", "Revenue share is only for companies earning revenue.");
        }

        // Deal-specific terms
        if (c instanceof EquityCampaign) {
            EquityCampaign eq = (EquityCampaign) c;
            if (!e.has("term1")) checkRange(e, "term1", "Pre-money valuation", eq.getPreMoneyValuation(), VALUATION_LOW, VALUATION_HIGH);
            if (!e.has("term2") && eq.getExistingShares() < 1) e.add("term2", "Existing number of shares must be at least 1.");
        } else if (c instanceof SAFECampaign) {
            SAFECampaign safe = (SAFECampaign) c;
            if (!e.has("term1")) checkRange(e, "term1", "Valuation cap", safe.getValuationCap(), VALUATION_LOW, VALUATION_HIGH);
        } else if (c instanceof RevenueShareCampaign) {
            RevenueShareCampaign rs = (RevenueShareCampaign) c;
            if (!e.has("term1")) checkRange(e, "term1", "Share of monthly revenue (%)", rs.getSharePercent(), REV_SHARE_LOW, REV_SHARE_HIGH);
            if (!e.has("term2")) checkRange(e, "term2", "Repayment multiple", rs.getMultiple(), MULTIPLE_LOW, MULTIPLE_HIGH);
        }

        // Minimum target and maximum
        double min = c.getMinTarget();
        double max = c.getMaximum();
        if (!e.has("minTarget")) checkRange(e, "minTarget", "Minimum target", min, MIN_TARGET_LOW, MIN_TARGET_HIGH);
        if (!e.has("maximum") && !e.has("minTarget")) {
            if (max < min || max > min * MAX_TIMES_MIN) {
                e.add("maximum", "Maximum must be from the minimum target up to 3 times it ("
                        + Util.money(min) + " to " + Util.money(min * MAX_TIMES_MIN) + ").");
            } else if (c.getValuation() > 0 && max > c.getValuation() * MAX_SHARE_OF_VALUATION) {
                e.add("maximum", "Maximum can be at most 25% of the valuation or cap ("
                        + Util.money(c.getValuation() * MAX_SHARE_OF_VALUATION) + "), so you don't sell most of the company in one round.");
            } else if (type.equals("REVENUE_SHARE") && max > c.getYearlyRevenue()) {
                e.add("maximum", "For revenue share the maximum can be at most one year of revenue ("
                        + Util.money(c.getYearlyRevenue()) + ").");
            }
        }

        // Minimum investment: at least $10 and at most 10% of the minimum target
        if (!e.has("minInvestment") && !e.has("minTarget")) {
            checkRange(e, "minInvestment", "Minimum investment", c.getMinInvestment(),
                    MIN_INVESTMENT_LOW, min * MIN_INVESTMENT_RATE);
        }

        if (!e.has("durationDays") && (c.getDurationDays() < DURATION_LOW || c.getDurationDays() > DURATION_HIGH)) {
            e.add("durationDays", "Campaign duration must be " + DURATION_LOW + " to " + DURATION_HIGH + " days.");
        }

        // Use of funds: 1 to 5 items that total exactly the maximum
        if (!e.has("useOfFunds")) {
            if (c.getFundCount() == 0) {
                e.add("useOfFunds", "Add at least one use of funds with an amount.");
            } else {
                for (int i = 0; i < c.getFundCount(); i++) {
                    if (Util.isBlank(c.getFundItem(i)) || c.getFundAmount(i) <= 0) {
                        e.add("useOfFunds", "Each use of funds needs a description and an amount above 0.");
                    }
                }
                if (!e.has("useOfFunds") && Math.abs(c.getUseOfFundsTotal() - max) > 0.01) {
                    e.add("useOfFunds", "Use of funds must total exactly the maximum (" + Util.money(max)
                            + "). Now: " + Util.money(c.getUseOfFundsTotal()) + ".");
                }
            }
        }
    }

    // ----- Step 5: Risks and declaration -----
    private static void checkRisks(Campaign c, FieldErrors e) {
        for (int i = 0; i < 3; i++) {
            if (c.getRisk(i).length() < RISK_MIN) {
                e.add("risk" + (i + 1), "Risk " + (i + 1) + " must be at least " + RISK_MIN + " characters.");
            }
        }
        if (!c.isDeclarationAccepted()) {
            e.add("declaration", "You must tick every box of the founder declaration to submit.");
        }
    }

    private static void checkRange(FieldErrors e, String field, String label, double value, double low, double high) {
        if (value < low || value > high) {
            e.add(field, label + " must be between " + Util.money(low).replace(".00", "")
                    + " and " + Util.money(high).replace(".00", "") + ".");
        }
    }

    private static boolean isSector(String sector) {
        for (int i = 0; i < Campaign.SECTORS.length; i++) {
            if (Campaign.SECTORS[i].equals(sector)) return true;
        }
        return false;
    }

    // =====================================================================
    //  Admin warnings: consistency flags + red-flag phrases
    // =====================================================================

    /** Every warning for the admin's review screen. Works even when the AI is offline. */
    public static String[] getFlags(Campaign c) {
        String[] flags = new String[20];
        int count = 0;

        if (c.getValuation() > HIGH_VALUATION_NO_REVENUE && c.getYearlyRevenue() <= 0) {
            flags[count] = "Valuation " + Util.money(c.getValuation()) + " is above $10,000,000 for a company with no revenue.";
            count++;
        }
        for (int m = 0; m < 2; m++) {
            if (c.getRevenue(m) > 0 && c.getRevenue(m + 1) > c.getRevenue(m) * 3) {
                flags[count] = "Revenue jumped more than 3x in one month (" + Util.money(c.getRevenue(m))
                        + " to " + Util.money(c.getRevenue(m + 1)) + ").";
                count++;
            }
        }
        try {
            LocalDate reg = Util.parseDate(c.getRegDate(), "Registration date");
            if (reg.isAfter(PlatformClock.today())) {
                flags[count] = "Registration date " + c.getRegDate() + " is in the future.";
                count++;
            }
        } catch (InvalidInputException e) {
            flags[count] = "Registration date is missing or not a real date.";
            count++;
        }
        if (c.hasPastIssues()) {
            flags[count] = "Founder disclosed a past failed company or legal dispute: " + c.getPastIssuesNote();
            count++;
        }

        String[] phrases = findRedFlagPhrases(c);
        for (int i = 0; i < phrases.length && count < flags.length; i++) {
            flags[count] = "Red-flag phrase found: \"" + phrases[i] + "\"";
            count++;
        }
        return Util.shrink(flags, count);
    }

    /** Which red-flag phrases appear anywhere in the founder's text (case ignored). */
    public static String[] findRedFlagPhrases(Campaign c) {
        String allText = (c.getTagline() + " " + c.getProblem() + " " + c.getRaisedBefore() + " "
                + c.getRisk(0) + " " + c.getRisk(1) + " " + c.getRisk(2) + " " + c.getPastIssuesNote()).toLowerCase();
        for (int i = 0; i < c.getFundCount(); i++) allText += " " + c.getFundItem(i).toLowerCase();

        String[] found = new String[RED_FLAG_PHRASES.length];
        int count = 0;
        for (int i = 0; i < RED_FLAG_PHRASES.length; i++) {
            if (allText.indexOf(RED_FLAG_PHRASES[i]) >= 0) {
                found[count] = RED_FLAG_PHRASES[i];
                count++;
            }
        }
        return Util.shrink(found, count);
    }
}
