/**
 * FundBridge: entry point. Loads the data (or creates the demo on the first run),
 * processes any deadlines that passed, then starts the web server.
 * Open the address it prints in a browser.
 */
public class Main {
    public static final int PORT = 8080;

    public static void main(String[] args) {
        System.out.println("FundBridge starting...");

        UserManager users = new UserManager();
        WalletManager wallets = new WalletManager();
        CampaignManager campaigns = new CampaignManager(users);
        InvestmentManager investments = new InvestmentManager(campaigns, users, wallets);
        campaigns.setInvestmentManager(investments);
        MarketManager market = new MarketManager(campaigns, users, wallets, investments);
        investments.setMarketManager(market);
        FileManager files = new FileManager(users, wallets, campaigns, investments);
        files.setMarketManager(market);
        ReportGenerator reports = new ReportGenerator(users, wallets, campaigns, investments);
        reports.setMarketManager(market);

        try {
            if (files.isFirstRun()) {
                System.out.println("First run: creating demo data...");
                DemoData demo = new DemoData(users, wallets, campaigns, investments);
                demo.setMarketManager(market);
                demo.create();
            } else {
                files.loadAll();
                System.out.println("Loaded " + users.getUserCount() + " users, " + campaigns.getCampaignCount()
                        + " campaigns, " + investments.getInvestmentCount() + " investments.");
            }
            users.ensureAdmin();

            String[] changes = campaigns.processDates();
            for (int i = 0; i < changes.length; i++) System.out.println("Deadline: " + changes[i]);
            files.saveAll();
        } catch (Exception e) {
            System.out.println("Could not prepare the data: " + e.getMessage());
            e.printStackTrace();
            return;
        }

        try {
            Server server = new Server(new ApiHandler(users, wallets, campaigns, investments, market, files, reports));
            // On a hosting service (e.g. Render) the PORT environment variable is set: use exactly that port,
            // reachable from outside. Locally it is not set, so we stay on localhost from 8080 upwards.
            String envPort = System.getenv("PORT");
            int port;
            if (envPort != null && !envPort.trim().isEmpty()) {
                port = server.start("0.0.0.0", Integer.parseInt(envPort.trim()), 1);
                System.out.println("Platform date: " + PlatformClock.todayText());
                System.out.println("FundBridge is running on port " + port + ".");
            } else {
                port = server.start(PORT);
                System.out.println("Platform date: " + PlatformClock.todayText());
                System.out.println("FundBridge is running. Open http://localhost:" + port + " in your browser.");
            }
            System.out.println("Demo logins: admin / admin123, founders aisha ben cara dev, investors ishmam lina pro (password demo123)");
            System.out.println("Press Ctrl+C here to stop.");
        } catch (Exception e) {
            System.out.println("Could not start the web server: " + e.getMessage());
        }
    }
}
