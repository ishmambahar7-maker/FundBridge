import java.time.LocalDate;

/**
 * One listing application and its funding state.
 * EquityCampaign, SAFECampaign and RevenueShareCampaign each calculate what an
 * investor receives in their own way (polymorphism).
 */
public abstract class Campaign {

    // ----- Status values (campaign lifecycle) -----
    public static final String DRAFT = "DRAFT";
    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String LIVE = "LIVE";
    public static final String PAUSED = "PAUSED";
    public static final String CLOSING = "CLOSING";   // early close: 2-day notice before FUNDED
    public static final String FUNDED = "FUNDED";
    public static final String FAILED = "FAILED";
    public static final String WITHDRAWN = "WITHDRAWN";
    public static final String REMOVED = "REMOVED";
    public static final String EXITED = "EXITED";       // company acquired: every holder paid out
    public static final String SHUT_DOWN = "SHUT_DOWN"; // company closed: holdings written off

    public static final String STAGE_PROTOTYPE = "PROTOTYPE";
    public static final String STAGE_REVENUE = "REVENUE";

    public static final String[] SECTORS = {
        "Technology", "Food and Beverage", "Retail", "Health", "Education",
        "Finance", "Clean Energy", "Agriculture", "Transport", "Other"
    };

    public static final int MAX_FOUNDERS = 5;
    public static final int MAX_OWNERS = 10;
    public static final int MAX_FUND_ITEMS = 5;
    public static final int CHECKLIST_SIZE = 7;

    // ----- Identity -----
    private String id;
    private String founderUsername;
    private String status;

    // ----- Step 1: Founders -----
    private String[] founderNames = new String[MAX_FOUNDERS];
    private String[] founderRoles = new String[MAX_FOUNDERS];
    private String[] founderLinks = new String[MAX_FOUNDERS];
    private int founderCount = 0;
    private boolean pastIssues;
    private String pastIssuesNote = "";

    // ----- Step 2: Company -----
    private String company = "";
    private String regNo = "";
    private String country = "";
    private String regDate = "";
    private String website = "";
    private String sector = "";
    private String stage = STAGE_PROTOTYPE;

    // ----- Step 3: Pitch and traction -----
    private String tagline = "";
    private String problem = "";
    private String productLink = "";
    private int customers;
    private double[] revenue = new double[3];   // last 3 months, oldest first
    private String evidenceLink = "";

    // ----- Step 4: Money and deal -----
    private String raisedBefore = "";
    private String debts = "";
    private String[] ownerNames = new String[MAX_OWNERS];
    private double[] ownerPercents = new double[MAX_OWNERS];
    private int ownerCount = 0;
    private String[] fundItems = new String[MAX_FUND_ITEMS];
    private double[] fundAmounts = new double[MAX_FUND_ITEMS];
    private int fundCount = 0;
    private double minTarget;
    private double maximum;
    private double minInvestment;
    private int durationDays;

    // ----- Step 5: Risks and declaration -----
    private String[] risks = {"", "", ""};
    private boolean declarationAccepted;

    // ----- Funding state -----
    private double raised;
    private double totalUnits;      // sum of units of ACTIVE/ISSUED investments
    private int investorCount;
    private String submittedDate = "";
    private String approvedDate = "";
    private String launchDate = "";
    private String deadline = "";
    private String noticeEndDate = "";   // used while CLOSING
    private double platformFee;
    private String fundedDate = "";      // when it became FUNDED (secondary market lock-up starts here)
    private double exitValuation;        // price the company was sold for (0 if shut down)
    private String exitDate = "";

    // ----- Review -----
    private boolean[] checklist = new boolean[CHECKLIST_SIZE];
    private String reviewer = "";
    private String rejectReason = "";
    private int reportCount;
    private String adminNote = "";

    public Campaign(String id, String founderUsername) {
        this.id = id;
        this.founderUsername = founderUsername;
        this.status = DRAFT;
    }

    /**
     * Copies every application and state field into another campaign object.
     * Used when the founder changes the deal type: a new EquityCampaign, SAFECampaign or
     * RevenueShareCampaign is made and gets everything typed so far. (Inside Campaign we can
     * read the private fields of any Campaign object, including other.)
     */
    public void copyApplicationTo(Campaign other) {
        other.status = status;
        for (int i = 0; i < founderCount; i++) other.addFounder(founderNames[i], founderRoles[i], founderLinks[i]);
        other.pastIssues = pastIssues;
        other.pastIssuesNote = pastIssuesNote;
        other.company = company;
        other.regNo = regNo;
        other.country = country;
        other.regDate = regDate;
        other.website = website;
        other.sector = sector;
        other.stage = stage;
        other.tagline = tagline;
        other.problem = problem;
        other.productLink = productLink;
        other.customers = customers;
        for (int m = 0; m < 3; m++) other.revenue[m] = revenue[m];
        other.evidenceLink = evidenceLink;
        other.raisedBefore = raisedBefore;
        other.debts = debts;
        for (int i = 0; i < ownerCount; i++) other.addOwner(ownerNames[i], ownerPercents[i]);
        for (int i = 0; i < fundCount; i++) other.addFundItem(fundItems[i], fundAmounts[i]);
        other.minTarget = minTarget;
        other.maximum = maximum;
        other.minInvestment = minInvestment;
        other.durationDays = durationDays;
        for (int i = 0; i < 3; i++) other.risks[i] = risks[i];
        other.declarationAccepted = declarationAccepted;
        other.rejectReason = rejectReason;
        other.submittedDate = submittedDate;
    }

    // ================= Abstract methods (each deal type overrides) =================

    /** EQUITY, SAFE or REVENUE_SHARE */
    public abstract String getType();

    /** Units for an amount: whole shares (Equity), dollars (SAFE), repayment cap (Revenue share). */
    public abstract double calculateUnits(double amount);

    /** What is actually charged. Equity charges only the whole shares; the rest stays in the wallet. */
    public abstract double calculateCost(double amount);

    /** One-line deal terms shown on cards, e.g. "SAFE · $2,000,000 cap · converts at the next funding round". */
    public abstract String describeTerms();

    /** What one investment is worth to the investor, shown in the wallet. */
    public abstract String describeHolding(Investment inv);

    /**
     * What one ISSUED investment is paid when the company is sold for exitValuation
     * (0 = the company shut down). Each deal type works this out differently.
     */
    public abstract double exitPayout(Investment inv, double exitValuation);

    /** Valuation or cap used for limits and the valuation multiple. Revenue share returns 0. */
    public abstract double getValuation();

    /** The two deal-specific fields saved in campaigns.txt (term1, term2). */
    public abstract double getTerm1();
    public abstract double getTerm2();

    // ================= Calculations shared by all types =================

    public double getAverageRevenue() {
        return (revenue[0] + revenue[1] + revenue[2]) / 3.0;
    }

    public double getYearlyRevenue() {
        return getAverageRevenue() * 12;
    }

    /** Growth from the oldest to the newest month, as a percentage. */
    public double getRevenueGrowth() {
        if (revenue[0] <= 0) return 0;
        return (revenue[2] - revenue[0]) / revenue[0] * 100;
    }

    /** "12.5x yearly revenue" or "no revenue yet" (included in the AI prompts). */
    public String getValuationMultipleText() {
        if (getValuation() <= 0) return "not applicable (revenue share)";
        if (getYearlyRevenue() <= 0) return "no revenue yet";
        return String.format("%.1fx yearly revenue", getValuation() / getYearlyRevenue());
    }

    public double getPercentOfMinimum() {
        if (minTarget <= 0) return 0;
        return raised / minTarget * 100;
    }

    public double getRemainingCapacity() {
        return Util.round2(maximum - raised);
    }

    public int getDaysLeft(LocalDate today) {
        if (deadline.isEmpty()) return durationDays;
        // toEpochDay() = days since 1 Jan 1970, so subtracting gives the days in between
        long days = LocalDate.parse(deadline).toEpochDay() - today.toEpochDay();
        return (int) Math.max(0, days);
    }

    public double getUseOfFundsTotal() {
        double total = 0;
        for (int i = 0; i < fundCount; i++) total += fundAmounts[i];
        return Util.round2(total);
    }

    public double getOwnershipTotal() {
        double total = 0;
        for (int i = 0; i < ownerCount; i++) total += ownerPercents[i];
        return Util.round2(total);
    }

    public boolean isChecklistComplete() {
        for (int i = 0; i < CHECKLIST_SIZE; i++) {
            if (!checklist[i]) return false;
        }
        return true;
    }

    /** "1101111" style text for campaigns.txt */
    public String getChecklistText() {
        String s = "";
        for (int i = 0; i < CHECKLIST_SIZE; i++) s += checklist[i] ? "1" : "0";
        return s;
    }

    public void setChecklistFromText(String s) {
        for (int i = 0; i < CHECKLIST_SIZE && i < s.length(); i++) checklist[i] = s.charAt(i) == '1';
    }

    /** Status values where the company still has an open campaign (one at a time per company). */
    public boolean isOpen() {
        return status.equals(DRAFT) || status.equals(PENDING) || status.equals(APPROVED)
                || status.equals(LIVE) || status.equals(PAUSED) || status.equals(CLOSING);
    }

    /** Only LIVE campaigns accept new money. */
    public boolean isAcceptingMoney() {
        return status.equals(LIVE);
    }

    // ================= Array-based lists (no Collections) =================

    public void clearFounders() { founderCount = 0; }

    public void addFounder(String name, String role, String link) {
        if (founderCount < MAX_FOUNDERS) {
            founderNames[founderCount] = name;
            founderRoles[founderCount] = role;
            founderLinks[founderCount] = link;
            founderCount++;
        }
    }

    public void clearOwners() { ownerCount = 0; }

    public void addOwner(String name, double percent) {
        if (ownerCount < MAX_OWNERS) {
            ownerNames[ownerCount] = name;
            ownerPercents[ownerCount] = percent;
            ownerCount++;
        }
    }

    public void clearFundItems() { fundCount = 0; }

    public void addFundItem(String item, double amount) {
        if (fundCount < MAX_FUND_ITEMS) {
            fundItems[fundCount] = item;
            fundAmounts[fundCount] = amount;
            fundCount++;
        }
    }

    // ================= Getters and setters =================

    public String getId() { return id; }
    public String getFounderUsername() { return founderUsername; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getFounderCount() { return founderCount; }
    public String getFounderName(int i) { return founderNames[i]; }
    public String getFounderRole(int i) { return founderRoles[i]; }
    public String getFounderLink(int i) { return founderLinks[i]; }
    public boolean hasPastIssues() { return pastIssues; }
    public void setPastIssues(boolean pastIssues) { this.pastIssues = pastIssues; }
    public String getPastIssuesNote() { return pastIssuesNote; }
    public void setPastIssuesNote(String s) { this.pastIssuesNote = s; }

    public String getCompany() { return company; }
    public void setCompany(String s) { this.company = s; }
    public String getRegNo() { return regNo; }
    public void setRegNo(String s) { this.regNo = s; }
    public String getCountry() { return country; }
    public void setCountry(String s) { this.country = s; }
    public String getRegDate() { return regDate; }
    public void setRegDate(String s) { this.regDate = s; }
    public String getWebsite() { return website; }
    public void setWebsite(String s) { this.website = s; }
    public String getSector() { return sector; }
    public void setSector(String s) { this.sector = s; }
    public String getStage() { return stage; }
    public void setStage(String s) { this.stage = s; }

    public String getTagline() { return tagline; }
    public void setTagline(String s) { this.tagline = s; }
    public String getProblem() { return problem; }
    public void setProblem(String s) { this.problem = s; }
    public String getProductLink() { return productLink; }
    public void setProductLink(String s) { this.productLink = s; }
    public int getCustomers() { return customers; }
    public void setCustomers(int n) { this.customers = n; }
    public double getRevenue(int month) { return revenue[month]; }
    public void setRevenue(int month, double amount) { revenue[month] = amount; }
    public String getEvidenceLink() { return evidenceLink; }
    public void setEvidenceLink(String s) { this.evidenceLink = s; }

    public String getRaisedBefore() { return raisedBefore; }
    public void setRaisedBefore(String s) { this.raisedBefore = s; }
    public String getDebts() { return debts; }
    public void setDebts(String s) { this.debts = s; }
    public int getOwnerCount() { return ownerCount; }
    public String getOwnerName(int i) { return ownerNames[i]; }
    public double getOwnerPercent(int i) { return ownerPercents[i]; }
    public int getFundCount() { return fundCount; }
    public String getFundItem(int i) { return fundItems[i]; }
    public double getFundAmount(int i) { return fundAmounts[i]; }
    public double getMinTarget() { return minTarget; }
    public void setMinTarget(double d) { this.minTarget = d; }
    public double getMaximum() { return maximum; }
    public void setMaximum(double d) { this.maximum = d; }
    public double getMinInvestment() { return minInvestment; }
    public void setMinInvestment(double d) { this.minInvestment = d; }
    public int getDurationDays() { return durationDays; }
    public void setDurationDays(int n) { this.durationDays = n; }

    public String getRisk(int i) { return risks[i]; }
    public void setRisk(int i, String s) { risks[i] = s; }
    public boolean isDeclarationAccepted() { return declarationAccepted; }
    public void setDeclarationAccepted(boolean b) { this.declarationAccepted = b; }

    public double getRaised() { return raised; }
    public void setRaised(double d) { this.raised = Util.round2(d); }
    public double getTotalUnits() { return totalUnits; }
    public void setTotalUnits(double d) { this.totalUnits = d; }
    public int getInvestorCount() { return investorCount; }
    public void setInvestorCount(int n) { this.investorCount = n; }
    public String getSubmittedDate() { return submittedDate; }
    public void setSubmittedDate(String s) { this.submittedDate = s; }
    public String getApprovedDate() { return approvedDate; }
    public void setApprovedDate(String s) { this.approvedDate = s; }
    public String getLaunchDate() { return launchDate; }
    public void setLaunchDate(String s) { this.launchDate = s; }
    public String getDeadline() { return deadline; }
    public void setDeadline(String s) { this.deadline = s; }
    public String getNoticeEndDate() { return noticeEndDate; }
    public void setNoticeEndDate(String s) { this.noticeEndDate = s; }
    public double getPlatformFee() { return platformFee; }
    public String getFundedDate() { return fundedDate; }
    public void setFundedDate(String s) { this.fundedDate = s; }
    public double getExitValuation() { return exitValuation; }
    public void setExitValuation(double d) { this.exitValuation = d; }
    public String getExitDate() { return exitDate; }
    public void setExitDate(String s) { this.exitDate = s; }

    /** Fully funded: not even one minimum investment fits under the maximum any more. */
    public boolean isFull() {
        return getRemainingCapacity() < minInvestment;
    }
    public void setPlatformFee(double d) { this.platformFee = Util.round2(d); }

    public boolean getChecklistItem(int i) { return checklist[i]; }
    public void setChecklistItem(int i, boolean b) { checklist[i] = b; }
    public String getReviewer() { return reviewer; }
    public void setReviewer(String s) { this.reviewer = s; }
    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String s) { this.rejectReason = s; }
    public int getReportCount() { return reportCount; }
    public void setReportCount(int n) { this.reportCount = n; }
    public String getAdminNote() { return adminNote; }
    public void setAdminNote(String s) { this.adminNote = s; }
}
