import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;

/**
 * Writes the wallet, campaign and platform reports as .txt files in the reports folder.
 * Each method returns the file path so the page can say where the report was saved.
 */
public class ReportGenerator {
    public static final String REPORT_FOLDER = "reports";
    private static final String LINE = "------------------------------------------------------------";

    private UserManager users;
    private WalletManager wallets;
    private CampaignManager campaigns;
    private InvestmentManager investments;

    public ReportGenerator(UserManager users, WalletManager wallets, CampaignManager campaigns, InvestmentManager investments) {
        this.users = users;
        this.wallets = wallets;
        this.campaigns = campaigns;
        this.investments = investments;
    }

    // =====================================================================
    //  Wallet report (investor)
    // =====================================================================

    public String walletReport(String username) throws IOException {
        File file = new File(REPORT_FOLDER, "wallet_" + username + ".txt");
        new File(REPORT_FOLDER).mkdirs();
        try (PrintWriter out = new PrintWriter(new FileWriter(file))) {
            User user = users.find(username);
            out.println("FUNDBRIDGE WALLET REPORT");
            out.println(LINE);
            out.println("Investor : " + user.getFullName() + " (" + username + ")");
            if (user instanceof Investor) out.println("Type     : " + ((Investor) user).getTypeLabel());
            out.println("Date     : " + PlatformClock.todayText());
            out.println();
            out.printf("Available         %15s%n", Util.money(wallets.getAvailable(username)));
            out.printf("Held in escrow    %15s%n", Util.money(investments.getHeldTotal(username)));
            out.printf("Invested          %15s%n", Util.money(investments.getInvestedTotal(username)));
            if (user instanceof RetailInvestor) {
                Investor inv = (Investor) user;
                out.printf("12-month limit    %15s (used %s)%n", Util.money(inv.getYearlyLimit()),
                        Util.money(investments.investedLast12Months(username)));
            }
            out.println();
            out.println("HOLDINGS");
            out.println(LINE);
            Investment[] holdings = investments.getHoldings(username);
            if (holdings.length == 0) out.println("No investments yet.");
            for (int i = 0; i < holdings.length; i++) {
                Investment h = holdings[i];
                Campaign c = campaigns.find(h.getCampaignId());
                String company = (c == null) ? h.getCampaignId() : c.getCompany();
                String detail = (c == null) ? "" : c.describeHolding(h);
                out.printf("%-5s %-26s %-10s %12s  %s%n", h.getId(), shorten(company, 26), h.getStatus(),
                        Util.money(h.getAmount()), detail);
            }
            out.println();
            out.println("HISTORY (newest first)");
            out.println(LINE);
            Transaction[] history = wallets.getHistory(username);
            for (int i = 0; i < history.length; i++) {
                Transaction t = history[i];
                out.printf("%-10s %-8s %12s  %-5s %s%n", t.getDate(), t.getType(), Util.money(t.getAmount()),
                        t.getCampaignId(), t.getNote());
            }
        }
        return file.getPath();
    }

    // =====================================================================
    //  Campaign report (founder / admin)
    // =====================================================================

    public String campaignReport(String campaignId) throws IOException, CampaignStateException {
        Campaign c = campaigns.findOrThrow(campaignId);
        File file = new File(REPORT_FOLDER, "campaign_" + c.getId() + ".txt");
        new File(REPORT_FOLDER).mkdirs();
        try (PrintWriter out = new PrintWriter(new FileWriter(file))) {
            out.println("FUNDBRIDGE CAMPAIGN REPORT: " + c.getId() + " " + c.getCompany());
            out.println(LINE);
            out.println("Date        : " + PlatformClock.todayText());
            out.println("Founder     : " + c.getFounderUsername());
            out.println("Status      : " + c.getStatus());
            out.println("Sector      : " + c.getSector() + " (" + c.getStage() + ")");
            out.println("Deal        : " + c.describeTerms());
            out.println("Min target  : " + Util.money(c.getMinTarget()) + "   Maximum: " + Util.money(c.getMaximum()));
            out.println("Raised      : " + Util.money(c.getRaised()) + String.format(" (%.1f%% of minimum)", c.getPercentOfMinimum()));
            out.println("Investors   : " + c.getInvestorCount());
            if (!c.getLaunchDate().isEmpty()) out.println("Launched    : " + c.getLaunchDate() + "   Deadline: " + c.getDeadline());
            if (c.getStatus().equals(Campaign.FUNDED)) {
                out.println("Platform fee: " + Util.money(c.getPlatformFee()) + "   Founder received: "
                        + Util.money(c.getRaised() - c.getPlatformFee()));
            }
            out.println("Valuation multiple: " + c.getValuationMultipleText());
            out.println();
            out.println("USE OF FUNDS");
            out.println(LINE);
            for (int i = 0; i < c.getFundCount(); i++) {
                out.printf("%-35s %15s%n", shorten(c.getFundItem(i), 35), Util.money(c.getFundAmount(i)));
            }
            out.println();
            out.println("CAP TABLE");
            out.println(LINE);
            String[] rows = capTable(c);
            for (int i = 0; i < rows.length; i++) out.println(rows[i]);
            out.println();
            String[] flags = ListingValidator.getFlags(c);
            out.println("AUTOMATIC FLAGS (" + flags.length + ")");
            out.println(LINE);
            for (int i = 0; i < flags.length; i++) out.println("- " + flags[i]);
        }
        return file.getPath();
    }

    /**
     * Who owns what. Investor names are never shown: they appear as Investor 1, 2, 3...
     * Equity shows shares and %; SAFE and revenue share show amounts only.
     */
    public String[] capTable(Campaign c) {
        Investment[] list = investments.getForCampaign(c.getId());
        String[] rows = new String[c.getOwnerCount() + list.length + 3];
        int n = 0;

        if (c instanceof EquityCampaign) {
            EquityCampaign eq = (EquityCampaign) c;
            double totalShares = eq.getExistingShares() + eq.getTotalUnits();
            rows[n] = String.format("%-24s %15s %10s", "Holder", "Shares", "Owned");
            n++;
            for (int i = 0; i < c.getOwnerCount(); i++) {
                double shares = eq.getExistingShares() * c.getOwnerPercent(i) / 100;
                rows[n] = String.format("%-24s %,15.0f %9.3f%%", shorten(c.getOwnerName(i), 24), shares, shares / totalShares * 100);
                n++;
            }
            for (int i = 0; i < list.length; i++) {
                rows[n] = String.format("%-24s %,15.0f %9.3f%%", "Investor " + (i + 1) + " (" + list[i].getStatus() + ")",
                        list[i].getUnits(), list[i].getUnits() / totalShares * 100);
                n++;
            }
            rows[n] = String.format("%-24s %,15.0f %9.3f%%", "TOTAL", totalShares, 100.0);
            n++;
        } else {
            rows[n] = String.format("%-24s %15s  %s", "Holder", "Amount", "Terms");
            n++;
            for (int i = 0; i < c.getOwnerCount(); i++) {
                rows[n] = String.format("%-24s %15s  %s", shorten(c.getOwnerName(i), 24),
                        Util.trimNumber(c.getOwnerPercent(i)) + "%", "current owner");
                n++;
            }
            for (int i = 0; i < list.length; i++) {
                rows[n] = String.format("%-24s %15s  %s", "Investor " + (i + 1) + " (" + list[i].getStatus() + ")",
                        Util.money(list[i].getAmount()), c.describeHolding(list[i]));
                n++;
            }
        }
        return Util.shrink(rows, n);
    }

    // =====================================================================
    //  Platform report (admin)
    // =====================================================================

    public String platformReport() throws IOException {
        File file = new File(REPORT_FOLDER, "platform_" + PlatformClock.todayText() + ".txt");
        new File(REPORT_FOLDER).mkdirs();
        try (PrintWriter out = new PrintWriter(new FileWriter(file))) {
            out.println("FUNDBRIDGE PLATFORM REPORT");
            out.println(LINE);
            out.println("Date: " + PlatformClock.todayText());
            out.println();
            out.println("USERS");
            out.println("Founders  : " + users.countRole("FOUNDER"));
            out.println("Investors : " + users.countRole("INVESTOR"));
            int suspended = 0;
            for (int i = 0; i < users.getUserCount(); i++) {
                if (!users.getUser(i).isActive()) suspended++;
            }
            out.println("Suspended : " + suspended);
            out.println();

            out.println("CAMPAIGNS BY STATUS");
            String[] statuses = {Campaign.DRAFT, Campaign.PENDING, Campaign.APPROVED, Campaign.LIVE, Campaign.PAUSED,
                    Campaign.CLOSING, Campaign.FUNDED, Campaign.FAILED, Campaign.WITHDRAWN, Campaign.REMOVED};
            for (int i = 0; i < statuses.length; i++) {
                out.printf("%-10s %3d%n", statuses[i], campaigns.getByStatus(statuses[i]).length);
            }
            out.println();

            double raisedFunded = 0;
            double fees = 0;
            double inEscrow = 0;
            for (int i = 0; i < campaigns.getCampaignCount(); i++) {
                Campaign c = campaigns.getCampaign(i);
                if (c.getStatus().equals(Campaign.FUNDED)) {
                    raisedFunded += c.getRaised();
                    fees += c.getPlatformFee();
                }
                if (c.getStatus().equals(Campaign.LIVE) || c.getStatus().equals(Campaign.CLOSING)
                        || c.getStatus().equals(Campaign.PAUSED)) {
                    inEscrow += c.getRaised();
                }
            }
            out.println("MONEY");
            out.println("Raised by funded campaigns : " + Util.money(raisedFunded));
            out.println("Platform fees earned (5%)  : " + Util.money(fees));
            out.println("Held in escrow now         : " + Util.money(inEscrow));
            out.println();

            out.println("CAMPAIGNS");
            out.println(LINE);
            for (int i = 0; i < campaigns.getCampaignCount(); i++) {
                Campaign c = campaigns.getCampaign(i);
                out.printf("%-5s %-26s %-10s %-14s %12s  reports: %d%n", c.getId(), shorten(c.getCompany(), 26),
                        c.getStatus(), c.getType(), Util.money(c.getRaised()), c.getReportCount());
                if (!c.getAdminNote().isEmpty()) out.println("      " + c.getAdminNote());
            }
            out.println();
            out.println("INVESTOR REPORTS (" + campaigns.getReportCount() + ")");
            out.println(LINE);
            for (int i = 0; i < campaigns.getReportCount(); i++) {
                CampaignReport r = campaigns.getReport(i);
                out.println(r.getDate() + "  " + r.getCampaignId() + "  " + r.getReason()
                        + (r.isReporterInvested() ? "  (reporter has invested)" : ""));
            }
        }
        return file.getPath();
    }

    private String shorten(String text, int max) {
        if (text.length() <= max) return text;
        return text.substring(0, max - 3) + "...";
    }
}
