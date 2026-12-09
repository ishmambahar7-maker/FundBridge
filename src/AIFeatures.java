import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;

/**
 * Builds the prompts for the AI features and turns the replies into AIResult objects.
 * The rule: Java does all the maths, the AI only does language. Every number in a
 * prompt was calculated by Java first.
 */
public class AIFeatures {
    public static final String UNAVAILABLE =
            "AI analysis is unavailable right now. You can still view the details and continue.";
    public static final String AI_FOLDER = "ai";

    // =====================================================================
    //  1. Pitch Coach (founder, listing form)
    // =====================================================================

    public static AIResult pitchCoach(String username, Campaign c) throws AIServiceException {
        String prompt = "You coach startup founders on their crowdfunding pitch. Read this listing application.\n\n"
                + describe(c)
                + "\n\nReply in exactly this format:\n"
                + "SCORE: (a number from 1 to 10)/10\n"
                + "- (tip 1)\n- (tip 2)\n- (tip 3)\n"
                + "Give exactly 3 tips, no more. Each tip is one sentence with one specific improvement to THIS pitch, "
                + "for example a missing number or an unclear claim.";
        String reply = AIHelper.ask(prompt);
        AIHelper.log(username, "PITCH_COACH", c.getId(), reply);
        String badge = findValue(reply, "SCORE:");
        String[][] items = {bulletsAfter(reply, "SCORE:", 3)};
        return new AIResult("PITCH_COACH", badge.isEmpty() ? AIResult.UNKNOWN : badge,
                new String[]{"Tips"}, items, reply);
    }

    // =====================================================================
    //  2. Review Assistant (admin, review screen)
    // =====================================================================

    public static AIResult reviewAssistant(String username, Campaign c) throws AIServiceException {
        String[] flags = ListingValidator.getFlags(c);
        String flagText = flags.length == 0 ? "none" : "";
        for (int i = 0; i < flags.length; i++) flagText += "\n- " + flags[i];

        String prompt = "You help the admin of a startup crowdfunding platform review a listing application for fraud, "
                + "misleading claims and quality. Be sceptical but fair.\n\n"
                + describe(c)
                + "\n\nAutomatic flags raised by the platform: " + flagText
                + "\n\nReply in exactly this format:\n"
                + "RECOMMEND: APPROVE or REVIEW CAREFULLY or REJECT\n"
                + "- (concern 1)\n- (concern 2)\n(at most 4 concerns, one sentence each, specific to this application)";
        String reply = AIHelper.ask(prompt);
        AIHelper.log(username, "REVIEW_ASSISTANT", c.getId(), reply);

        reply = addRecommendLabel(reply);
        String value = findValue(reply, "RECOMMEND:").toUpperCase();
        String badge = AIResult.UNKNOWN;
        if (value.indexOf("REVIEW") >= 0) badge = "REVIEW CAREFULLY";
        else if (value.indexOf("REJECT") >= 0) badge = "REJECT";
        else if (value.indexOf("APPROVE") >= 0) badge = "APPROVE";
        String[][] items = {bulletsAfter(reply, "RECOMMEND:", 4)};
        return new AIResult("REVIEW_ASSISTANT", badge, new String[]{"Concerns"}, items, reply);
    }

    // =====================================================================
    //  3. Due Diligence Report (investor, campaign page) - the headline feature
    // =====================================================================

    /**
     * Returns the saved report from ai/C001.txt if the application has not changed since,
     * otherwise asks the AI and saves the new report. Saves credits and keeps answers stable.
     */
    public static AIResult dueDiligence(String username, Campaign c) throws AIServiceException {
        String reply = readCached(c);
        if (reply == null) {
            String prompt = "You are an independent analyst helping a beginner investor judge a startup crowdfunding "
                    + "campaign. You never say whether to invest; you explain strengths, risks and what to ask.\n\n"
                    + describe(c)
                    + "\n\nReply in exactly this format:\n"
                    + "RISK: LOW or MEDIUM or HIGH\n"
                    + "STRENGTHS:\n- (at most 3 lines)\n"
                    + "RED FLAGS:\n- (at most 3 lines)\n"
                    + "QUESTIONS:\n- (at most 3 questions the investor should ask the founder)\n"
                    + "STRENGTHS must be genuine positives only. Never put a criticism, doubt or warning under STRENGTHS. "
                    + "If you find no real strengths, write exactly one line: - None found in the information provided.\n"
                    + "Judge whether the valuation looks high for the stage using the valuation multiple given: if it looks high, "
                    + "say so under RED FLAGS; mention it under STRENGTHS only if it looks reasonable or low. "
                    + "Be specific to this company. Write nothing after the QUESTIONS lines.";
            reply = AIHelper.ask(prompt);
            saveCache(c, reply);
            AIHelper.log(username, "DUE_DILIGENCE", c.getId(), reply);
        }
        return parseDueDiligence(reply);
    }

    public static AIResult parseDueDiligence(String reply) {
        String value = findValue(reply, "RISK:").toUpperCase();
        String badge = AIResult.UNKNOWN;
        if (value.indexOf("HIGH") >= 0) badge = "HIGH";
        else if (value.indexOf("MEDIUM") >= 0) badge = "MEDIUM";
        else if (value.indexOf("LOW") >= 0) badge = "LOW";
        String[] names = {"Strengths", "Red flags", "Questions"};
        String[][] items = {
            bulletsAfter(reply, "STRENGTHS:", 3),
            bulletsAfter(reply, "RED FLAGS:", 3),
            bulletsAfter(reply, "QUESTIONS:", 3)
        };
        return new AIResult("DUE_DILIGENCE", badge, names, items, reply);
    }

    /** The risk badge for a campaign card, or "" if no report has been made yet (no AI call). */
    public static String getCachedRisk(Campaign c) {
        String reply = readCached(c);
        if (reply == null) return "";
        return parseDueDiligence(reply).getBadge();
    }

    // =====================================================================
    //  4. Explain This Deal (investor, invest dialog)
    // =====================================================================

    /** javaNumbers comes from InvestmentManager.quote(), so the AI never calculates anything. */
    public static AIResult explainDeal(String username, Campaign c, String javaNumbers) throws AIServiceException {
        String prompt = "Explain this startup investment to a complete beginner in under 120 words. "
                + "Use ONLY the numbers given below and never calculate new ones. Cover what they are buying, "
                + "how they could make money, and what happens if the company fails. Do not tell them whether to invest.\n\n"
                + (c instanceof SAFECampaign
                    ? "This is a SAFE. Point out that a high ownership percentage from a low next-round valuation is NOT a gain "
                      + "(the stake is still only worth the money put in), and that the investor only makes money if the next round "
                      + "values the company above the cap. Also mention the case where it never converts. "
                    : "")
                + "\nCompany: " + c.getCompany() + " (" + c.getSector() + ")\n"
                + "Deal: " + c.describeTerms() + "\n"
                + "Numbers calculated by the platform:\n" + javaNumbers;
        String reply = AIHelper.ask(prompt);
        AIHelper.log(username, "EXPLAIN_DEAL", c.getId(), reply);
        return new AIResult("EXPLAIN_DEAL", "Explained", new String[0], new String[0][0], reply);
    }

    // =====================================================================
    //  5. Ask the AI (chat box on every campaign page)
    // =====================================================================

    /**
     * Answers an investor's own question using only this campaign's information.
     * If the question mentions an amount, the page first gets Java's numbers (javaNumbers).
     */
    public static AIResult askAI(String username, Campaign c, String question, String javaNumbers)
            throws AIServiceException, InvalidInputException {
        question = Util.clean(question);
        if (question.length() < 5) throw new InvalidInputException("Type a question of at least 5 characters.");
        if (question.length() > 300) throw new InvalidInputException("Keep the question under 300 characters.");

        String prompt = "You answer a beginner investor's question about ONE startup crowdfunding campaign. "
                + "Use only the campaign information below and general knowledge of how crowdfunding works. "
                + "Never say whether to invest; explain and point out risks. If the information is not given, say so. "
                + "Answer in at most 100 words.\n\n"
                + describe(c)
                + "\n\nPlatform rules: all-or-nothing on the minimum target by the deadline (refund if missed); "
                + "investors can cancel while the campaign is live and more than 2 days remain; 5% fee is paid by the founder only.";
        if (!javaNumbers.isEmpty()) {
            prompt += "\n\nNumbers calculated by the platform for this question (use only these):\n" + javaNumbers;
        }
        prompt += "\n\nQuestion: " + question;

        String reply = AIHelper.ask(prompt);
        AIHelper.log(username, "ASK_AI question=\"" + question + "\"", c.getId(), reply);
        return new AIResult("ASK_AI", "Answer", new String[0], new String[0][0], reply);
    }

    /** Finds the first amount in a question, e.g. "what does $500 buy" gives "500". "" if none. */
    public static String findAmount(String question) {
        String digits = "";
        for (int i = 0; i < question.length(); i++) {
            char ch = question.charAt(i);
            if (Character.isDigit(ch) || (ch == '.' && !digits.isEmpty())) {
                digits += ch;
            } else if (ch == ',' && !digits.isEmpty()) {
                continue;   // 1,000 is read as 1000
            } else if (!digits.isEmpty()) {
                break;
            }
        }
        if (digits.indexOf('.') == digits.length() - 1 && !digits.isEmpty()) digits = digits.substring(0, digits.length() - 1);
        return digits;
    }

    // =====================================================================
    //  6. Investor update draft (founder, after launch)
    // =====================================================================

    /**
     * Turns the founder's rough notes into a short investor update. The AI only writes;
     * the platform's numbers (raised, investors, revenue) are given to it by Java.
     * Returns {title, body}.
     */
    public static String[] draftUpdate(String username, Campaign c, String notes) throws AIServiceException, InvalidInputException {
        notes = Util.clean(notes);
        if (notes.length() < 10) throw new InvalidInputException("Write a few notes first (at least 10 characters): what happened this month?");
        String prompt = "You help a startup founder write a short, honest update to the people who invested in their company.\n"
                + "Company: " + c.getCompany() + " (" + c.getSector() + "). Campaign status: " + c.getStatus() + ".\n"
                + "Platform numbers: raised " + Util.money(c.getRaised()) + " from " + c.getInvestorCount() + " investors"
                + (c.getStage().equals(Campaign.STAGE_REVENUE) ? ", recent average revenue " + Util.money(c.getAverageRevenue()) + " a month" : "") + ".\n"
                + "Founder's notes: " + notes + "\n\n"
                + "Write the update in a friendly, factual tone, 80 to 150 words, in one paragraph. Use only facts from the notes and "
                + "the platform numbers; never invent numbers, customers or promises of returns. Mention one risk or challenge honestly if the notes give one.\n"
                + "Reply in exactly this format:\nTITLE: (a title of at most 60 characters)\nBODY: (the update)";
        String reply = AIHelper.ask(prompt);
        AIHelper.log(username, "UPDATE_DRAFT", c.getId(), reply);
        String title = findValue(reply, "TITLE:");
        int at = reply.indexOf("BODY:");
        String body = at >= 0 ? reply.substring(at + 5).trim() : reply.trim();
        if (title.isEmpty()) title = c.getCompany() + " update";
        if (title.length() > CampaignManager.UPDATE_TITLE_MAX) title = title.substring(0, CampaignManager.UPDATE_TITLE_MAX);
        return new String[]{Util.clean(title), Util.clean(body)};
    }

    // =====================================================================
    //  7. AI Copilot (investor, browse page): questions across all campaigns
    // =====================================================================

    /**
     * Answers questions that compare several campaigns or relate them to the investor's own
     * portfolio ("health startups with a minimum under $100, which has the lowest valuation
     * multiple?"). Java builds the whole fact sheet; the AI only reads and explains it.
     */
    public static AIResult copilot(String username, String question, String factSheet)
            throws AIServiceException, InvalidInputException {
        question = Util.clean(question);
        if (question.length() < 5) throw new InvalidInputException("Type a question of at least 5 characters.");
        if (question.length() > 300) throw new InvalidInputException("Keep the question under 300 characters.");
        String prompt = "You are FundBridge Copilot. You help a beginner investor explore startup crowdfunding campaigns and "
                + "understand their own portfolio. Use ONLY the facts below; every number was calculated by the platform, "
                + "so never calculate or invent new numbers. Always refer to a campaign by its ID in square brackets, like [C002], "
                + "so the investor can click it. You may compare, filter and explain trade-offs, but never tell the investor "
                + "to invest or not, and never promise returns. If the facts do not answer the question, say so. "
                + "Answer in at most 150 words.\n\n"
                + factSheet + "\n\nQuestion: " + question;
        String reply = AIHelper.ask(prompt);
        AIHelper.log(username, "COPILOT question=\"" + question + "\"", "-", reply);
        return new AIResult("COPILOT", "Answer", new String[0], new String[0][0], reply);
    }

    // =====================================================================
    //  Shared helpers
    // =====================================================================

    /** Everything the AI needs to know about a campaign, with Java-calculated numbers. */
    public static String describe(Campaign c) {
        String text = "Today's platform date: " + PlatformClock.todayText()
                + "\nCompany: " + c.getCompany() + ", registered in " + c.getCountry() + " on " + c.getRegDate()
                + companyAge(c.getRegDate())
                + "\nSector: " + c.getSector() + ". Stage: "
                + (c.getStage().equals(Campaign.STAGE_REVENUE) ? "earning revenue" : "prototype, no revenue yet")
                + "\nTagline: " + c.getTagline()
                + "\nProblem and solution: " + c.getProblem()
                + "\nCustomers or users: " + c.getCustomers();
        if (c.getStage().equals(Campaign.STAGE_REVENUE)) {
            text += "\nRevenue for the last 3 months: " + Util.money(c.getRevenue(0)) + ", " + Util.money(c.getRevenue(1))
                    + ", " + Util.money(c.getRevenue(2)) + String.format(" (growth over 3 months: %.1f%%)", c.getRevenueGrowth())
                    + "\nAverage monthly revenue (calculated by FundBridge): " + Util.money(c.getAverageRevenue())
                    + ". Yearly revenue: " + Util.money(c.getYearlyRevenue());
        }
        text += "\nFounders:";
        for (int i = 0; i < c.getFounderCount(); i++) text += " " + c.getFounderName(i) + " (" + c.getFounderRole(i) + ");";
        text += "\nPast failed company or legal dispute: " + (c.hasPastIssues() ? "Yes. " + c.getPastIssuesNote() : "No");
        text += "\nMoney raised before: " + c.getRaisedBefore() + ". Existing debts: " + c.getDebts();
        text += "\nDeal: " + c.describeTerms();
        text += "\nValuation multiple: " + c.getValuationMultipleText();
        text += "\nMinimum target " + Util.money(c.getMinTarget()) + ", maximum " + Util.money(c.getMaximum())
                + ", minimum investment " + Util.money(c.getMinInvestment()) + ", duration " + c.getDurationDays() + " days";
        if (c.getRaised() > 0) {
            text += "\nRaised so far: " + Util.money(c.getRaised()) + " from " + c.getInvestorCount() + " investors"
                    + String.format(" (%.0f%% of minimum)", c.getPercentOfMinimum());
        }
        text += "\nUse of funds:";
        double fundTotal = 0;
        for (int i = 0; i < c.getFundCount(); i++) {
            text += " " + c.getFundItem(i) + " " + Util.money(c.getFundAmount(i)) + ";";
            fundTotal += c.getFundAmount(i);
        }
        if (c.getFundCount() == 0) text += " not filled in yet";
        else text += " total " + Util.money(fundTotal) + (Math.abs(fundTotal - c.getMaximum()) < 0.01
                ? " (equal to the maximum, as the platform requires)" : " (the maximum is " + Util.money(c.getMaximum()) + ")");
        text += "\nRisks stated by the founder: " + c.getRisk(0) + "; " + c.getRisk(1) + "; " + c.getRisk(2);
        text += "\n(All numbers above were calculated by FundBridge. Use them exactly as given and do not work out new averages, ages or totals.)";
        return text;
    }

    /** " (about 15 months old)", worked out by Java so the AI never has to do date maths. */
    private static String companyAge(String regDate) {
        try {
            java.time.LocalDate reg = java.time.LocalDate.parse(regDate);
            long months = java.time.temporal.ChronoUnit.MONTHS.between(reg, PlatformClock.today());
            if (months < 0) return " (a date in the future)";
            if (months < 1) return " (less than a month old)";
            if (months < 24) return " (about " + months + " month" + (months == 1 ? "" : "s") + " old)";
            return " (about " + (months / 12) + " years old)";
        } catch (Exception e) {
            return "";
        }
    }

    /** The text after a label on its line, e.g. findValue("SCORE: 7/10", "SCORE:") gives "7/10". */
    /**
     * The AI sometimes writes just "REJECT" on the first line instead of "RECOMMEND: REJECT".
     * If so, add the label so the badge and the concerns can still be read.
     */
    public static String addRecommendLabel(String reply) {
        if (!findValue(reply, "RECOMMEND:").isEmpty()) return reply;
        String[] lines = cleanReply(reply).split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String upper = line.toUpperCase();
            if (upper.indexOf("REJECT") == 0 || upper.indexOf("APPROVE") == 0 || upper.indexOf("REVIEW") == 0) {
                lines[i] = "RECOMMEND: " + line;
                String fixed = "";
                for (int k = 0; k < lines.length; k++) fixed += (k > 0 ? "\n" : "") + lines[k];
                return fixed;
            }
            return reply;   // first line is something else: leave the reply as it is
        }
        return reply;
    }

    public static String findValue(String reply, String label) {
        String[] lines = cleanReply(reply).split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.toUpperCase().indexOf(label) == 0) return line.substring(label.length()).trim();
        }
        return "";
    }

    /**
     * The bullet lines (starting with - or a number) after a heading, stopping at the next
     * heading in capitals ending with a colon. At most max items.
     */
    public static String[] bulletsAfter(String reply, String heading, int max) {
        String[] lines = cleanReply(reply).split("\n");
        String[] found = new String[max];
        int count = 0;
        boolean inside = false;
        for (int i = 0; i < lines.length && count < max; i++) {
            String line = lines[i].trim();
            if (line.toUpperCase().indexOf(heading) == 0) {
                inside = true;
                continue;
            }
            if (!inside || line.isEmpty()) continue;
            if (isHeading(line)) break;
            if (line.charAt(0) == '-' || line.charAt(0) == '\u2022') {
                found[count] = line.substring(1).trim();
                count++;
            } else if (Character.isDigit(line.charAt(0)) && line.length() > 2 && (line.charAt(1) == '.' || line.charAt(1) == ')')) {
                found[count] = line.substring(2).trim();
                count++;
            }
        }
        return Util.shrink(found, count);
    }

    /** "RED FLAGS:" or "QUESTIONS:" style lines: capitals ending in a colon. */
    private static boolean isHeading(String line) {
        return line.charAt(line.length() - 1) == ':' && line.equals(line.toUpperCase()) && line.charAt(0) != '-';
    }

    /** Removes Markdown the AI sometimes adds anyway (** and #). */
    private static String cleanReply(String reply) {
        return reply.replace("**", "").replace("#", "").replace("\r", "");
    }

    // ----- Due diligence cache: ai/C001.txt, first line SUBMITTED=<date> -----

    private static String readCached(Campaign c) {
        File file = new File(AI_FOLDER, c.getId() + ".txt");
        if (!file.exists()) return null;
        String text = "";
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String first = reader.readLine();
            if (first == null || !first.equals("SUBMITTED=" + c.getSubmittedDate())) return null;   // application changed
            String line;
            while ((line = reader.readLine()) != null) text += line + "\n";
        } catch (IOException e) {
            return null;
        }
        return text.trim().isEmpty() ? null : text.trim();
    }

    private static void saveCache(Campaign c, String reply) {
        new File(AI_FOLDER).mkdirs();
        try (PrintWriter out = new PrintWriter(new FileWriter(new File(AI_FOLDER, c.getId() + ".txt")))) {
            out.println("SUBMITTED=" + c.getSubmittedDate());
            out.println(reply);
        } catch (IOException e) {
            System.out.println("Could not save the AI report for " + c.getId());
        }
    }
}
