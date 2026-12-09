import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;

/**
 * Saves and loads every .txt file in the data folder.
 * One record per line, fields separated by |, lists inside a field use ; and ~.
 * An empty field is saved as - so that split("\\|") always gives the same number of fields.
 */
public class FileManager {
    public static final String DATA_FOLDER = "data";
    public static final String EMPTY = "-";

    private UserManager users;
    private WalletManager wallets;
    private CampaignManager campaigns;
    private InvestmentManager investments;
    private MarketManager market;   // optional: set with setMarketManager

    public void setMarketManager(MarketManager market) {
        this.market = market;
    }

    public FileManager(UserManager users, WalletManager wallets, CampaignManager campaigns, InvestmentManager investments) {
        this.users = users;
        this.wallets = wallets;
        this.campaigns = campaigns;
        this.investments = investments;
    }

    /** True the very first time the program runs (no users.txt yet), so demo data is needed. */
    public boolean isFirstRun() {
        return !new File(DATA_FOLDER, "users.txt").exists();
    }

    // =====================================================================
    //  Save
    // =====================================================================

    /** Writes every file. Called after every change, so nothing is lost if the program stops. */
    public void saveAll() throws IOException {
        new File(DATA_FOLDER).mkdirs();

        PrintWriter out = open("users.txt");
        for (int i = 0; i < users.getUserCount(); i++) out.println(users.getUser(i).toFileLine());
        out.close();

        out = open("agreements.txt");
        for (int i = 0; i < users.getAgreementCount(); i++) out.println(users.getAgreement(i).toFileLine());
        out.close();

        out = open("wallets.txt");
        for (int i = 0; i < wallets.getWalletCount(); i++) out.println(wallets.getWalletAt(i).toFileLine());
        out.close();

        out = open("transactions.txt");
        for (int i = 0; i < wallets.getTransactionCount(); i++) out.println(wallets.getTransaction(i).toFileLine());
        out.close();

        out = open("campaigns.txt");
        for (int i = 0; i < campaigns.getCampaignCount(); i++) out.println(campaignToLine(campaigns.getCampaign(i)));
        out.close();

        out = open("investments.txt");
        for (int i = 0; i < investments.getInvestmentCount(); i++) out.println(investments.getInvestment(i).toFileLine());
        out.close();

        out = open("rejections.txt");
        for (int i = 0; i < campaigns.getRejectionCount(); i++) out.println(campaigns.getRejection(i).toFileLine());
        out.close();

        out = open("flags.txt");
        for (int i = 0; i < campaigns.getReportCount(); i++) out.println(campaigns.getReport(i).toFileLine());
        out.close();

        if (market != null) {
            out = open("listings.txt");
            for (int i = 0; i < market.getListingCount(); i++) out.println(market.getListing(i).toFileLine());
            out.close();

            out = open("trades.txt");
            for (int i = 0; i < market.getTradeCount(); i++) out.println(market.getTrade(i).toFileLine());
            out.close();
        }

        out = open("updates.txt");
        for (int i = 0; i < campaigns.getUpdateCount(); i++) out.println(campaigns.getUpdate(i).toFileLine());
        out.close();

        out = open("system.txt");
        out.println("today=" + PlatformClock.todayText());
        out.close();
    }

    private PrintWriter open(String fileName) throws IOException {
        return new PrintWriter(new FileWriter(new File(DATA_FOLDER, fileName)));
    }

    /** Empty text becomes "-" so the line keeps every field. */
    private static String out(String text) {
        if (text == null || text.isEmpty()) return EMPTY;
        return text;
    }

    /** "-" read back becomes empty text again. */
    private static String in(String text) {
        if (text.equals(EMPTY)) return "";
        return text;
    }

    /**
     * One line of campaigns.txt (47 fields):
     * type|id|founder|status|company|regNo|country|regDate|website|sector|stage|tagline|problem|
     * productLink|customers|rev1;rev2;rev3|evidenceLink|founders|pastIssues|pastIssuesNote|raisedBefore|
     * debts|owners|useOfFunds|risks|minTarget|maximum|raised|minInvest|duration|launchDate|deadline|
     * term1|term2|checklist|rejectReason|reportCount|declaration|submitted|approved|noticeEnd|reviewer|fee|adminNote|
     * fundedDate|exitValuation|exitDate
     */
    public static String campaignToLine(Campaign c) {
        String founders = "";
        for (int i = 0; i < c.getFounderCount(); i++) {
            if (i > 0) founders += ";";
            founders += out(c.getFounderName(i)) + "~" + out(c.getFounderRole(i)) + "~" + out(c.getFounderLink(i));
        }
        String owners = "";
        for (int i = 0; i < c.getOwnerCount(); i++) {
            if (i > 0) owners += ";";
            owners += out(c.getOwnerName(i)) + "~" + Util.trimNumber(c.getOwnerPercent(i));
        }
        String funds = "";
        for (int i = 0; i < c.getFundCount(); i++) {
            if (i > 0) funds += ";";
            funds += out(c.getFundItem(i)) + "~" + Util.money2(c.getFundAmount(i));
        }
        String revenue = Util.money2(c.getRevenue(0)) + ";" + Util.money2(c.getRevenue(1)) + ";" + Util.money2(c.getRevenue(2));
        String risks = out(c.getRisk(0)) + ";" + out(c.getRisk(1)) + ";" + out(c.getRisk(2));

        return c.getType() + "|" + c.getId() + "|" + c.getFounderUsername() + "|" + c.getStatus() + "|"
                + out(c.getCompany()) + "|" + out(c.getRegNo()) + "|" + out(c.getCountry()) + "|" + out(c.getRegDate()) + "|"
                + out(c.getWebsite()) + "|" + out(c.getSector()) + "|" + out(c.getStage()) + "|" + out(c.getTagline()) + "|"
                + out(c.getProblem()) + "|" + out(c.getProductLink()) + "|" + c.getCustomers() + "|" + revenue + "|"
                + out(c.getEvidenceLink()) + "|" + out(founders) + "|" + c.hasPastIssues() + "|" + out(c.getPastIssuesNote()) + "|"
                + out(c.getRaisedBefore()) + "|" + out(c.getDebts()) + "|" + out(owners) + "|" + out(funds) + "|" + risks + "|"
                + Util.money2(c.getMinTarget()) + "|" + Util.money2(c.getMaximum()) + "|" + Util.money2(c.getRaised()) + "|"
                + Util.money2(c.getMinInvestment()) + "|" + c.getDurationDays() + "|" + out(c.getLaunchDate()) + "|"
                + out(c.getDeadline()) + "|" + Util.trimNumber(c.getTerm1()) + "|" + Util.trimNumber(c.getTerm2()) + "|"
                + c.getChecklistText() + "|" + out(c.getRejectReason()) + "|" + c.getReportCount() + "|"
                + c.isDeclarationAccepted() + "|" + out(c.getSubmittedDate()) + "|" + out(c.getApprovedDate()) + "|"
                + out(c.getNoticeEndDate()) + "|" + out(c.getReviewer()) + "|" + Util.money2(c.getPlatformFee()) + "|"
                + out(c.getAdminNote()) + "|" + out(c.getFundedDate()) + "|" + Util.money2(c.getExitValuation()) + "|"
                + out(c.getExitDate());
    }

    // =====================================================================
    //  Load
    // =====================================================================

    /**
     * Reads every file back. A damaged line is skipped with a message instead of
     * crashing, so one bad line never stops the whole program.
     */
    public void loadAll() {
        String[] lines = readLines("system.txt");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].indexOf("today=") == 0) {
                try {
                    PlatformClock.setToday(LocalDate.parse(lines[i].substring(6).trim()));
                } catch (Exception e) {
                    System.out.println("system.txt: bad date, using the real date instead.");
                }
            }
        }

        lines = readLines("users.txt");
        for (int i = 0; i < lines.length; i++) {
            try {
                users.addUser(userFromLine(lines[i]));
            } catch (Exception e) {
                skip("users.txt", i, e);
            }
        }

        lines = readLines("agreements.txt");
        for (int i = 0; i < lines.length; i++) {
            try {
                String[] f = lines[i].split("\\|");
                users.addAgreement(new Agreement(f[0], f[1], Integer.parseInt(f[2]), f[3]));
            } catch (Exception e) {
                skip("agreements.txt", i, e);
            }
        }

        lines = readLines("wallets.txt");
        for (int i = 0; i < lines.length; i++) {
            try {
                String[] f = lines[i].split("\\|");
                wallets.addWallet(new Wallet(f[0], Double.parseDouble(f[1])));
            } catch (Exception e) {
                skip("wallets.txt", i, e);
            }
        }

        lines = readLines("transactions.txt");
        for (int i = 0; i < lines.length; i++) {
            try {
                String[] f = lines[i].split("\\|");
                wallets.addTransaction(new Transaction(f[0], f[1], f[2], f[3], Double.parseDouble(f[4]), f[5], f[6]));
            } catch (Exception e) {
                skip("transactions.txt", i, e);
            }
        }

        lines = readLines("campaigns.txt");
        for (int i = 0; i < lines.length; i++) {
            try {
                campaigns.addCampaign(campaignFromLine(lines[i]));
            } catch (Exception e) {
                skip("campaigns.txt", i, e);
            }
        }

        lines = readLines("investments.txt");
        for (int i = 0; i < lines.length; i++) {
            try {
                String[] f = lines[i].split("\\|");
                Investment inv = new Investment(f[0], f[1], f[2], Double.parseDouble(f[3]), f[4], f[5],
                        Double.parseDouble(f[6]), Double.parseDouble(f[7]));
                if (f.length > 8) inv.setOrigin(f[8]);
                investments.addInvestment(inv);
            } catch (Exception e) {
                skip("investments.txt", i, e);
            }
        }

        lines = readLines("rejections.txt");
        for (int i = 0; i < lines.length; i++) {
            try {
                String[] f = lines[i].split("\\|");
                campaigns.addRejection(new Rejection(f[0], f[1], f[2], f[3], f[4]));
            } catch (Exception e) {
                skip("rejections.txt", i, e);
            }
        }

        lines = readLines("flags.txt");
        for (int i = 0; i < lines.length; i++) {
            try {
                String[] f = lines[i].split("\\|");
                campaigns.addReport(new CampaignReport(f[0], f[1], f[2], f[3], f[4].equals("true")));
            } catch (Exception e) {
                skip("flags.txt", i, e);
            }
        }

        lines = readLines("updates.txt");
        for (int i = 0; i < lines.length; i++) {
            try {
                String[] f = lines[i].split("\\|");
                campaigns.addUpdate(new Update(f[0], f[1], f[2], f[3], f[4], f[5]));
            } catch (Exception e) {
                skip("updates.txt", i, e);
            }
        }

        if (market != null) {
            lines = readLines("listings.txt");
            for (int i = 0; i < lines.length; i++) {
                try {
                    String[] f = lines[i].split("\\|");
                    market.addListing(new Listing(f[0], f[1], f[2], Integer.parseInt(f[3]), Integer.parseInt(f[4]),
                            Double.parseDouble(f[5]), f[6], f[7]));
                } catch (Exception e) {
                    skip("listings.txt", i, e);
                }
            }
            lines = readLines("trades.txt");
            for (int i = 0; i < lines.length; i++) {
                try {
                    String[] f = lines[i].split("\\|");
                    market.addTrade(new Trade(f[0], f[1], f[2], f[3], f[4], Integer.parseInt(f[5]),
                            Double.parseDouble(f[6]), Double.parseDouble(f[7]), f[8]));
                } catch (Exception e) {
                    skip("trades.txt", i, e);
                }
            }
        }

        // raised, shares and investor counts are recalculated from the investments, so they always match.
        // A FAILED, WITHDRAWN or REMOVED campaign keeps its saved total: its money was refunded, but
        // "raised $600 of $1,000" is still its true history.
        for (int i = 0; i < campaigns.getCampaignCount(); i++) {
            Campaign c = campaigns.getCampaign(i);
            String s = c.getStatus();
            if (s.equals(Campaign.FAILED) || s.equals(Campaign.WITHDRAWN) || s.equals(Campaign.REMOVED)) continue;
            // After FUNDED, shares only change hands on the secondary market: recount the shares and
            // holders, but keep the saved amount raised (a resale must not change what the campaign raised).
            boolean finished = s.equals(Campaign.FUNDED) || s.equals(Campaign.EXITED) || s.equals(Campaign.SHUT_DOWN);
            double savedRaised = c.getRaised();
            investments.recalculate(c);
            if (finished) c.setRaised(savedRaised);
        }
    }

    private void skip(String file, int lineIndex, Exception e) {
        System.out.println(file + " line " + (lineIndex + 1) + " skipped (damaged): " + e.getMessage());
    }

    /** All non-empty lines of a data file, or an empty array if the file does not exist yet. */
    private String[] readLines(String fileName) {
        File file = new File(DATA_FOLDER, fileName);
        if (!file.exists()) return new String[0];
        String[] lines = new String[100];
        int count = 0;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                if (count == lines.length) {
                    String[] bigger = new String[lines.length * 2];
                    for (int i = 0; i < count; i++) bigger[i] = lines[i];
                    lines = bigger;
                }
                lines[count] = line;
                count++;
            }
        } catch (IOException e) {
            System.out.println("Could not read " + fileName + ": " + e.getMessage());
        }
        return Util.shrink(lines, count);
    }

    /** role|username|password|fullName|active|verification|annualIncome */
    private User userFromLine(String line) throws InvalidInputException {
        String[] f = line.split("\\|");
        String role = f[0];
        User user;
        if (role.equals("FOUNDER")) user = new Founder(f[1], f[2], f[3]);
        else if (role.equals("ADMIN")) user = new Admin(f[1], f[2], f[3]);
        else if (role.equals("RETAIL")) user = new RetailInvestor(f[1], f[2], f[3], Double.parseDouble(f[6]));
        else if (role.equals("PROFESSIONAL")) user = new ProfessionalInvestor(f[1], f[2], f[3], Double.parseDouble(f[6]));
        else throw new InvalidInputException("unknown role " + role);
        user.setActive(f[4].equals("true"));
        user.setVerificationLevel(f[5]);
        return user;
    }

    /** Reads the fields written by campaignToLine, in the same order (44 in older files, 47 now). */
    public static Campaign campaignFromLine(String line) {
        String[] f = line.split("\\|");
        Campaign c = CampaignManager.makeCampaign(f[0], f[1], f[2]);
        c.setStatus(f[3]);
        c.setCompany(in(f[4]));
        c.setRegNo(in(f[5]));
        c.setCountry(in(f[6]));
        c.setRegDate(in(f[7]));
        c.setWebsite(in(f[8]));
        c.setSector(in(f[9]));
        c.setStage(in(f[10]));
        c.setTagline(in(f[11]));
        c.setProblem(in(f[12]));
        c.setProductLink(in(f[13]));
        c.setCustomers(Integer.parseInt(f[14]));
        String[] rev = f[15].split(";");
        for (int m = 0; m < 3; m++) c.setRevenue(m, Double.parseDouble(rev[m]));
        c.setEvidenceLink(in(f[16]));

        if (!f[17].equals(EMPTY)) {
            String[] founders = f[17].split(";");
            for (int i = 0; i < founders.length; i++) {
                String[] parts = founders[i].split("~");
                c.addFounder(in(parts[0]), in(parts[1]), in(parts[2]));
            }
        }
        c.setPastIssues(f[18].equals("true"));
        c.setPastIssuesNote(in(f[19]));
        c.setRaisedBefore(in(f[20]));
        c.setDebts(in(f[21]));
        if (!f[22].equals(EMPTY)) {
            String[] owners = f[22].split(";");
            for (int i = 0; i < owners.length; i++) {
                String[] parts = owners[i].split("~");
                c.addOwner(in(parts[0]), Double.parseDouble(parts[1]));
            }
        }
        if (!f[23].equals(EMPTY)) {
            String[] funds = f[23].split(";");
            for (int i = 0; i < funds.length; i++) {
                String[] parts = funds[i].split("~");
                c.addFundItem(in(parts[0]), Double.parseDouble(parts[1]));
            }
        }
        String[] risks = f[24].split(";");
        for (int i = 0; i < 3 && i < risks.length; i++) c.setRisk(i, in(risks[i]));

        c.setMinTarget(Double.parseDouble(f[25]));
        c.setMaximum(Double.parseDouble(f[26]));
        c.setRaised(Double.parseDouble(f[27]));
        c.setMinInvestment(Double.parseDouble(f[28]));
        c.setDurationDays(Integer.parseInt(f[29]));
        c.setLaunchDate(in(f[30]));
        c.setDeadline(in(f[31]));
        setTerms(c, Double.parseDouble(f[32]), Double.parseDouble(f[33]));
        c.setChecklistFromText(f[34]);
        c.setRejectReason(in(f[35]));
        c.setReportCount(Integer.parseInt(f[36]));
        c.setDeclarationAccepted(f[37].equals("true"));
        c.setSubmittedDate(in(f[38]));
        c.setApprovedDate(in(f[39]));
        c.setNoticeEndDate(in(f[40]));
        c.setReviewer(in(f[41]));
        c.setPlatformFee(Double.parseDouble(f[42]));
        c.setAdminNote(in(f[43]));
        if (f.length > 46) {   // fields added later; older files simply don't have them
            c.setFundedDate(in(f[44]));
            c.setExitValuation(Double.parseDouble(f[45]));
            c.setExitDate(in(f[46]));
        } else if (c.getStatus().equals(Campaign.FUNDED)) {
            c.setFundedDate(c.getNoticeEndDate().isEmpty() ? c.getDeadline() : c.getNoticeEndDate());
        }
        return c;
    }

    /** term1 and term2 mean different things for each deal type. */
    private static void setTerms(Campaign c, double term1, double term2) {
        if (c instanceof EquityCampaign) {
            ((EquityCampaign) c).setPreMoneyValuation(term1);
            ((EquityCampaign) c).setExistingShares((long) term2);
        } else if (c instanceof SAFECampaign) {
            ((SAFECampaign) c).setValuationCap(term1);
        } else if (c instanceof RevenueShareCampaign) {
            ((RevenueShareCampaign) c).setSharePercent(term1);
            ((RevenueShareCampaign) c).setMultiple(term2);
        }
    }
}
