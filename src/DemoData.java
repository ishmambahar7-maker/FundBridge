/**
 * Creates the demo accounts and campaigns on the very first run.
 * Everything is made through the real managers (the same calls the web pages use),
 * so the demo data follows every rule.
 *
 * Demo logins (password for all non-admin users: demo123)
 *   admin / admin123        Admin
 *   aisha, ben, cara, dev   Founders
 *   ishmam                  Retail investor, income $24,000
 *   lina                    Retail investor, income $60,000
 *   pro                     Professional investor
 */
public class DemoData {
    public static final String PASSWORD = "demo123";

    private UserManager users;
    private WalletManager wallets;
    private CampaignManager campaigns;
    private InvestmentManager investments;
    private MarketManager market;

    public DemoData(UserManager users, WalletManager wallets, CampaignManager campaigns, InvestmentManager investments) {
        this.users = users;
        this.wallets = wallets;
        this.campaigns = campaigns;
        this.investments = investments;
        this.market = new MarketManager(campaigns, users, wallets, investments);
    }

    /** Use the program's own market (so the demo listings are saved with the rest). */
    public void setMarketManager(MarketManager market) {
        this.market = market;
    }

    public void create() throws Exception {
        // Start 45 days in the past so Kopi Kita can be funded, pass its 30-day lock-up
        // and be traded on the secondary market before "today"
        java.time.LocalDate realToday = PlatformClock.today();
        PlatformClock.setToday(realToday.minusDays(45));

        users.ensureAdmin();
        users.register("FOUNDER", "aisha", PASSWORD, "Aisha Rahman", "", "", true);
        users.register("FOUNDER", "ben", PASSWORD, "Ben Tan Wei Ming", "", "", true);
        users.register("FOUNDER", "cara", PASSWORD, "Cara Lim", "", "", true);
        users.register("FOUNDER", "dev", PASSWORD, "Dev Kumar", "", "", true);
        users.register("INVESTOR", "ishmam", PASSWORD, "Ishmam Bahar", "RETAIL", "24000", true);
        users.register("INVESTOR", "lina", PASSWORD, "Lina Hassan", "RETAIL", "60000", true);
        users.register("INVESTOR", "pro", PASSWORD, "Priya Rao", "PROFESSIONAL", "250000", true);
        users.setVerification("aisha", "BUSINESS");
        users.setVerification("ben", "IDENTITY");
        users.setVerification("dev", "BUSINESS");

        wallets.deposit("ishmam", "5000");
        wallets.deposit("lina", "8000");
        wallets.deposit("pro", "80000");

        // ---- C001: already FUNDED (equity), finished before today ----
        String funded = application("dev", "Kopi Kita Sdn Bhd", "202301045678", "Malaysia", "2023-03-10",
                "https://kopikita.example.com", "Food and Beverage", "REVENUE",
                "Specialty kopi kiosks inside LRT stations",
                "Commuters in Kuala Lumpur want good coffee but have no time to queue at cafes. Kopi Kita runs small kiosks inside LRT stations "
                        + "that serve local kopi in under 60 seconds, with pre-ordering through a simple app.",
                "https://kopikita.example.com/app", "5400", "21000", "23500", "26000",
                "EQUITY", "1500000", "1500000", "20000", "30000", "7",
                "New kiosks at 3 stations", "18000", "Espresso machines", "8000", "Marketing", "4000", 10,
                "Dev Kumar", "CEO", "Rental contracts with the rail operator may not be renewed");
        campaigns.approve("admin", funded, ticks());
        campaigns.launch("dev", funded);
        investments.invest("pro", funded, "18000", true);
        investments.invest("lina", funded, "2500", true);
        investments.invest("ishmam", funded, "600", true);

        PlatformClock.setToday(realToday.minusDays(37));
        campaigns.processDates();   // C001 reaches its deadline and becomes FUNDED

        campaigns.postUpdate("dev", funded, "Thank you, we are funded!",
                "We raised $21,100 from 3 investors, above our $20,000 minimum. The money is going into kiosks at three new LRT stations, "
                + "starting with KL Sentral next month. The espresso machines are ordered. Our biggest challenge is the rail operator's "
                + "approval timeline, which we will report on in our next update.");

        PlatformClock.setToday(realToday.minusDays(6));
        campaigns.postUpdate("dev", funded, "Two new kiosks open",
                "KL Sentral and Masjid Jamek kiosks are now open, and daily orders across all kiosks are up compared to last month. "
                + "Rent at the new stations is higher than we planned, so we are testing a smaller menu to keep costs down.");

        // Secondary market: Priya sells some Kopi Kita shares, Ishmam buys a few (lock-up is over)
        Listing sale = market.list("pro", funded, "3000", "1.15");
        market.buy("ishmam", sale.getId(), "400");
        market.list("lina", funded, "800", "1.25");

        PlatformClock.setToday(realToday);

        // ---- C002: LIVE equity, revenue stage, already past its minimum target ----
        String green = application("aisha", "GreenCart Ltd", "UK20240117", "United Kingdom", "2024-01-17",
                "https://greencart.example.com", "Retail", "REVENUE",
                "Zero-waste groceries delivered by cargo bike",
                "Supermarket deliveries create plastic waste and van traffic. GreenCart delivers groceries in reusable crates by cargo bike, "
                        + "collects the crates on the next order and works with local farms for fresh stock in central London.",
                "https://greencart.example.com/app", "1200", "8000", "9000", "10000",
                "EQUITY", "900000", "900000", "50000", "100000", "30",
                "Marketing", "30000", "Hiring two riders", "50000", "Stock", "20000", 50,
                "Aisha Rahman", "CEO", "Large supermarkets could copy the reusable crate model");
        campaigns.approve("admin", green, ticks());
        campaigns.launch("aisha", green);
        investments.invest("pro", green, "47000", true);
        investments.invest("lina", green, "2500", true);
        investments.invest("ishmam", green, "500", true);

        // ---- C003: LIVE SAFE, prototype stage ----
        String medi = application("ben", "MediMate Health Sdn Bhd", "202401009988", "Malaysia", "2024-06-02",
                "https://medimate.example.com", "Health", "PROTOTYPE",
                "Medicine reminders that families can see",
                "Elderly patients often miss doses and their children cannot check from work. MediMate is a smart pill box with an app that "
                        + "alerts family members when a dose is missed and keeps a simple history for the next doctor visit.",
                "https://medimate.example.com/demo", "150", "0", "0", "0",
                "SAFE", "2000000", "0", "20000", "40000", "45",
                "Manufacturing first 500 units", "25000", "App development", "10000", "Clinic pilots", "5000", 20,
                "Ben Tan Wei Ming", "Founder", "Medical device approval could take longer than planned");
        campaigns.approve("admin", medi, ticks());
        campaigns.launch("ben", medi);
        investments.invest("pro", medi, "8000", true);

        // ---- C004: LIVE revenue share ----
        String solar = application("cara", "SunRoof Kits Sdn Bhd", "202205031122", "Malaysia", "2022-05-03",
                "https://sunroof.example.com", "Clean Energy", "REVENUE",
                "Plug-in solar kits for terrace house roofs",
                "Malaysian homeowners want lower electricity bills but full solar installations are expensive. SunRoof sells small plug-in "
                        + "kits that a licensed installer fits in one morning, paid back through lower monthly bills.",
                "https://sunroof.example.com/kits", "320", "14000", "15500", "17000",
                "REVENUE_SHARE", "5", "1.5", "30000", "60000", "40",
                "Inventory of 200 kits", "40000", "Installer training", "12000", "Marketing", "8000", 100,
                "Cara Lim", "Managing Director", "A cut in electricity tariffs would make the kits less attractive");
        campaigns.approve("admin", solar, ticks());
        campaigns.launch("cara", solar);
        investments.invest("lina", solar, "1000", true);

        // ---- C005: PENDING review, with red flags for the admin demo ----
        String crypto = application("aisha", "CoinTutor Ltd", "UK20250902", "United Kingdom", "2025-09-02",
                "https://cointutor.example.com", "Education", "REVENUE",
                "Guaranteed crypto profits for beginners, risk-free",
                "Beginners lose money trading crypto because they do not understand it. CoinTutor teaches simple trading strategies with "
                        + "live signals so students can double your money within months while learning at their own pace online.",
                "https://cointutor.example.com", "90", "1000", "1500", "6000",
                "SAFE", "12000000", "0", "100000", "300000", "60",
                "Paid advertising", "200000", "Signal software", "100000", "", "", 100,
                "Aisha Rahman", "Director", "Crypto prices can fall and students could lose money");

        // ---- C006: DRAFT, half filled ----
        Campaign draft = campaigns.createDraft("ben");
        Params p = new Params();
        p.add("founderName1", "Ben Tan Wei Ming");
        p.add("founderRole1", "Founder");
        p.add("founderLink1", "https://linkedin.com/in/bentan");
        p.add("pastIssues", "NO");
        campaigns.saveStep("ben", draft.getId(), 1, p);

        System.out.println("Demo data created: " + campaigns.getCampaignCount() + " campaigns, " + users.getUserCount()
                + " users (pending review: " + crypto + ").");
    }

    /** Fills all 5 steps through the real form code and submits the application. Returns the id. */
    private String application(String founder, String company, String regNo, String country, String regDate,
                               String website, String sector, String stage, String tagline, String problem,
                               String productLink, String customers, String rev1, String rev2, String rev3,
                               String dealType, String term1, String term2, String minTarget, String maximum,
                               String duration, String item1, String amount1, String item2, String amount2,
                               String item3, String amount3, int minInvestment,
                               String founderName, String founderRole, String mainRisk) throws Exception {
        Campaign c = campaigns.createDraft(founder);
        String id = c.getId();

        Params p = new Params();
        p.add("founderName1", founderName);
        p.add("founderRole1", founderRole);
        p.add("founderLink1", "https://linkedin.com/in/" + founder);
        p.add("pastIssues", "NO");
        save(founder, id, 1, p);

        p = new Params();
        p.add("company", company);
        p.add("regNo", regNo);
        p.add("country", country);
        p.add("regDate", regDate);
        p.add("website", website);
        p.add("sector", sector);
        p.add("stage", stage);
        save(founder, id, 2, p);

        p = new Params();
        p.add("tagline", tagline);
        p.add("problem", problem);
        p.add("productLink", productLink);
        p.add("customers", customers);
        p.add("rev1", rev1);
        p.add("rev2", rev2);
        p.add("rev3", rev3);
        p.add("evidenceLink", website + "/revenue-statement");
        save(founder, id, 3, p);

        p = new Params();
        p.add("raisedBefore", "Founder savings only");
        p.add("debts", "None");
        p.add("ownerName1", founderName);
        p.add("ownerPct1", "100");
        p.add("fundItem1", item1);
        p.add("fundAmount1", amount1);
        p.add("fundItem2", item2);
        p.add("fundAmount2", amount2);
        p.add("fundItem3", item3);
        p.add("fundAmount3", amount3);
        p.add("dealType", dealType);
        p.add("term1", term1);
        p.add("term2", term2);
        p.add("minTarget", minTarget);
        p.add("maximum", maximum);
        p.add("minInvestment", "" + minInvestment);
        p.add("durationDays", duration);
        save(founder, id, 4, p);

        p = new Params();
        p.add("risk1", mainRisk);
        p.add("risk2", "We may need more money than planned before reaching profit");
        p.add("risk3", "The business depends heavily on the founding team");
        for (int i = 1; i <= LegalTexts.FOUNDER_DECLARATION.length; i++) p.add("decl" + i, "true");
        save(founder, id, 5, p);

        campaigns.submit(founder, id);
        return id;
    }

    /** Saves a step and stops with a clear message if the demo data itself breaks a rule. */
    private void save(String founder, String id, int step, Params p) throws Exception {
        FieldErrors e = campaigns.saveStep(founder, id, step, p);
        if (e.hasErrors()) throw new InvalidInputException("Demo data " + id + " step " + step + ": " + e.toText());
    }

    private boolean[] ticks() {
        boolean[] t = new boolean[Campaign.CHECKLIST_SIZE];
        for (int i = 0; i < t.length; i++) t[i] = true;
        return t;
    }
}
