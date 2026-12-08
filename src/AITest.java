/**
 * T05 test program: runs every AI feature on the demo campaigns against the real API
 * and checks the reply format. Run it from the project folder (where config.txt is):
 *
 *     java -cp bin AITest        (after compiling src into bin)
 *     java -cp bin AITest 3      (runs the Due Diligence prompt 3 times)
 *
 * It does not touch the data folder: the demo is built in memory only.
 * Findings (format followed? time per call?) go into report sections 3.6 and 6.
 */
public class AITest {
    public static void main(String[] args) {
        int repeats = 1;
        if (args.length > 0) {
            try {
                repeats = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.out.println("First argument must be a number of repeats; using 1.");
            }
        }

        UserManager users = new UserManager();
        WalletManager wallets = new WalletManager();
        CampaignManager campaigns = new CampaignManager(users);
        InvestmentManager investments = new InvestmentManager(campaigns, users, wallets);
        campaigns.setInvestmentManager(investments);
        try {
            new DemoData(users, wallets, campaigns, investments).create();
        } catch (Exception e) {
            System.out.println("Demo data failed: " + e.getMessage());
            return;
        }

        Campaign equity = campaigns.find("C002");   // GreenCart, equity, earning revenue
        Campaign safe = campaigns.find("C003");     // MediMate, SAFE, prototype
        Campaign pending = campaigns.find("C005");  // CoinTutor, full of red flags

        String[] names = {
            "Pitch Coach (C002 equity)",
            "Review Assistant (C005, should NOT say APPROVE)",
            "Due Diligence (C002 equity)",
            "Explain This Deal (C003 SAFE, $500)",
            "Ask the AI (C002)"
        };
        int passed = 0;
        int total = 0;

        for (int round = 1; round <= repeats; round++) {
            System.out.println("\n=========== ROUND " + round + " of " + repeats + " ===========");
            for (int feature = 0; feature < names.length; feature++) {
                total++;
                System.out.println("\n--- " + names[feature] + " ---");
                long start = System.currentTimeMillis();
                try {
                    AIResult r = callFeature(feature, equity, safe, pending, investments);
                    double seconds = (System.currentTimeMillis() - start) / 1000.0;
                    if (printResult(r, seconds)) passed++;
                } catch (AIServiceException e) {
                    System.out.println("AIServiceException: " + e.getMessage());
                    System.out.println("Page would show: " + AIFeatures.UNAVAILABLE);
                } catch (Exception e) {
                    System.out.println(e.getClass().getSimpleName() + ": " + e.getMessage());
                }
            }
        }

        System.out.println("\n=========== SUMMARY ===========");
        System.out.println(passed + " of " + total + " calls returned a correctly formatted reply.");
        System.out.println("Every reply was also logged to " + AIHelper.LOG_FILE + ".");
        System.out.println("Check your credit usage on the ILMU console and note it in the report.");
    }

    /** Calls one AI feature (0 to 4) on the demo campaigns. */
    private static AIResult callFeature(int feature, Campaign equity, Campaign safe, Campaign pending,
                                        InvestmentManager investments) throws Exception {
        if (feature == 0) {
            return AIFeatures.pitchCoach("aisha", equity);
        } else if (feature == 1) {
            return AIFeatures.reviewAssistant("admin", pending);
        } else if (feature == 2) {
            // delete the saved report so every round really calls the API
            new java.io.File(AIFeatures.AI_FOLDER, equity.getId() + ".txt").delete();
            return AIFeatures.dueDiligence("ishmam", equity);
        } else if (feature == 3) {
            String numbers = investments.quote("ishmam", safe.getId(), "500");
            return AIFeatures.explainDeal("ishmam", safe, numbers);
        } else {
            String question = "What happens to my $500 if they miss the minimum target?";
            String amount = AIFeatures.findAmount(question);
            String numbers = amount.isEmpty() ? "" : investments.quote("ishmam", equity.getId(), amount);
            return AIFeatures.askAI("ishmam", equity, question, numbers);
        }
    }

    /** Prints a result and says whether the AI followed the format (badge found, no Markdown). */
    private static boolean printResult(AIResult r, double seconds) {
        System.out.println("Badge: " + r.getBadge() + "   (" + seconds + " s)");
        for (int i = 0; i < r.getSectionCount(); i++) {
            System.out.println(r.getSectionName(i) + ":");
            String[] items = r.getSectionItems(i);
            for (int k = 0; k < items.length; k++) System.out.println("  - " + items[k]);
        }
        System.out.println("Raw reply:\n" + r.getRaw());
        boolean markdown = r.getRaw().indexOf("**") >= 0 || r.getRaw().indexOf("##") >= 0;
        boolean ok = r.isFormatted() && !markdown;
        if (ok) System.out.println("FORMAT OK");
        else if (markdown) System.out.println("FORMAT PROBLEM (Markdown found)");
        else System.out.println("FORMAT PROBLEM (badge Unknown)");
        return ok;
    }
}
