import java.time.LocalDate;

/**
 * Every campaign on the platform and its lifecycle:
 * DRAFT -> PENDING -> APPROVED -> LIVE -> FUNDED or FAILED
 * (plus PAUSED, CLOSING, WITHDRAWN and REMOVED). Campaign[] + counter only.
 */
public class CampaignManager {
    public static final int APPROVAL_EXPIRY_DAYS = 30;
    public static final int REJECTION_LIMIT = 3;
    public static final int REJECTION_WINDOW_MONTHS = 6;
    public static final int EARLY_CLOSE_NOTICE_DAYS = 2;

    private Campaign[] campaigns = new Campaign[50];
    private int campaignCount = 0;
    private int nextNumber = 1;

    private Rejection[] rejections = new Rejection[50];
    private int rejectionCount = 0;

    private CampaignReport[] reports = new CampaignReport[50];
    private int reportCount = 0;

    private Update[] updates = new Update[50];
    private int updateCount = 0;
    private int nextUpdateNumber = 1;

    private UserManager users;
    private InvestmentManager investments;   // set after both managers exist

    public CampaignManager(UserManager users) {
        this.users = users;
    }

    public void setInvestmentManager(InvestmentManager investments) {
        this.investments = investments;
    }

    // =====================================================================
    //  Founder: create and fill in the application
    // =====================================================================

    /** Starts an empty Equity draft; the deal type can be changed in step 4. */
    public Campaign createDraft(String founderUsername) throws InvalidInputException {
        if (!(users.find(founderUsername) instanceof Founder)) {
            throw new InvalidInputException("Only founders can create campaigns.");
        }
        Campaign c = makeCampaign("EQUITY", Util.nextId("C", nextNumber), founderUsername);
        addCampaign(c);
        return c;
    }

    /** Makes the right subclass for a deal type (EQUITY, SAFE or REVENUE_SHARE). */
    public static Campaign makeCampaign(String type, String id, String founderUsername) {
        if (type.equals("SAFE")) return new SAFECampaign(id, founderUsername);
        if (type.equals("REVENUE_SHARE")) return new RevenueShareCampaign(id, founderUsername);
        return new EquityCampaign(id, founderUsername);
    }

    /**
     * Saves one step of the form (Save draft or Next). Values are stored even if some are
     * wrong, so nothing typed is lost. Returns that step's errors (empty if all good).
     */
    public FieldErrors saveStep(String founderUsername, String campaignId, int step, Params p)
            throws CampaignStateException, InvalidInputException {
        Campaign c = findOwned(founderUsername, campaignId);
        if (!c.getStatus().equals(Campaign.DRAFT)) {
            throw new CampaignStateException("Campaign " + campaignId + " is " + c.getStatus()
                    + ". Only a DRAFT can be edited. A LIVE campaign can be withdrawn instead.");
        }
        if (step < 1 || step > 5) throw new InvalidInputException("Step must be 1 to 5.");

        FieldErrors errors = new FieldErrors();
        if (step == 4) c = changeTypeIfNeeded(c, Util.clean(p.get("dealType")));
        applyStep(c, step, p, errors);
        ListingValidator.checkStep(c, step, errors);
        if (step == 2) checkCompanyRules(c, errors);
        return errors;
    }

    /** Copies the form fields of one step into the campaign, noting numbers that can't be read. */
    private void applyStep(Campaign c, int step, Params p, FieldErrors e) {
        if (step == 1) {
            c.clearFounders();
            for (int i = 1; i <= Campaign.MAX_FOUNDERS; i++) {
                String name = Util.clean(p.get("founderName" + i));
                String role = Util.clean(p.get("founderRole" + i));
                String link = Util.clean(p.get("founderLink" + i));
                if (name.isEmpty() && role.isEmpty() && link.isEmpty()) continue;
                c.addFounder(name, role, link);
            }
            c.setPastIssues(p.get("pastIssues").equals("YES"));
            c.setPastIssuesNote(c.hasPastIssues() ? Util.clean(p.get("pastIssuesNote")) : "");
        } else if (step == 2) {
            c.setCompany(Util.clean(p.get("company")));
            c.setRegNo(Util.clean(p.get("regNo")).toUpperCase());
            c.setCountry(Util.clean(p.get("country")));
            c.setRegDate(Util.clean(p.get("regDate")));
            c.setWebsite(Util.clean(p.get("website")));
            c.setSector(Util.clean(p.get("sector")));
            c.setStage(Util.clean(p.get("stage")).toUpperCase());
        } else if (step == 3) {
            c.setTagline(Util.clean(p.get("tagline")));
            c.setProblem(Util.clean(p.get("problem")));
            c.setProductLink(Util.clean(p.get("productLink")));
            c.setCustomers((int) readNumber(p, "customers", "Number of customers or users", true, e));
            for (int m = 0; m < 3; m++) {
                if (c.getStage().equals(Campaign.STAGE_REVENUE)) {
                    c.setRevenue(m, readNumber(p, "rev" + (m + 1), "Revenue for month " + (m + 1), false, e));
                } else {
                    c.setRevenue(m, 0);   // revenue questions are not shown for prototypes
                }
            }
            c.setEvidenceLink(c.getStage().equals(Campaign.STAGE_REVENUE) ? Util.clean(p.get("evidenceLink")) : "");
        } else if (step == 4) {
            c.setRaisedBefore(Util.clean(p.get("raisedBefore")));
            c.setDebts(Util.clean(p.get("debts")));
            c.clearOwners();
            for (int i = 1; i <= Campaign.MAX_OWNERS; i++) {
                String name = Util.clean(p.get("ownerName" + i));
                String pct = p.get("ownerPct" + i);
                if (name.isEmpty() && Util.isBlank(pct)) continue;
                c.addOwner(name, readNumber(p, "ownerPct" + i, "Owner " + i + " percentage", false, e, "owners"));
            }
            c.clearFundItems();
            for (int i = 1; i <= Campaign.MAX_FUND_ITEMS; i++) {
                String item = Util.clean(p.get("fundItem" + i));
                String amount = p.get("fundAmount" + i);
                if (item.isEmpty() && Util.isBlank(amount)) continue;
                c.addFundItem(item, readNumber(p, "fundAmount" + i, "Use of funds amount " + i, false, e, "useOfFunds"));
            }
            applyTerms(c, p, e);
            c.setMinTarget(readNumber(p, "minTarget", "Minimum target", false, e));
            c.setMaximum(readNumber(p, "maximum", "Maximum", false, e));
            c.setMinInvestment(readNumber(p, "minInvestment", "Minimum investment", false, e));
            c.setDurationDays((int) readNumber(p, "durationDays", "Campaign duration", true, e));
        } else if (step == 5) {
            for (int i = 0; i < 3; i++) c.setRisk(i, Util.clean(p.get("risk" + (i + 1))));
            boolean allTicked = true;
            for (int i = 1; i <= LegalTexts.FOUNDER_DECLARATION.length; i++) {
                if (!p.isTicked("decl" + i)) allTicked = false;
            }
            c.setDeclarationAccepted(allTicked);
        }
    }

    /** The two deal-specific fields: valuation + shares, cap, or revenue % + multiple. */
    private void applyTerms(Campaign c, Params p, FieldErrors e) {
        if (c instanceof EquityCampaign) {
            EquityCampaign eq = (EquityCampaign) c;
            eq.setPreMoneyValuation(readNumber(p, "term1", "Pre-money valuation", false, e));
            eq.setExistingShares((long) readNumber(p, "term2", "Existing number of shares", true, e));
        } else if (c instanceof SAFECampaign) {
            ((SAFECampaign) c).setValuationCap(readNumber(p, "term1", "Valuation cap", false, e));
        } else if (c instanceof RevenueShareCampaign) {
            RevenueShareCampaign rs = (RevenueShareCampaign) c;
            rs.setSharePercent(readNumber(p, "term1", "Share of monthly revenue", false, e));
            rs.setMultiple(readNumber(p, "term2", "Repayment multiple", false, e));
        }
    }

    private double readNumber(Params p, String key, String label, boolean whole, FieldErrors e) {
        return readNumber(p, key, label, whole, e, key);
    }

    /** Reads a number; if it can't be read, records an error on errorField and stores 0 (the error is shown). */
    private double readNumber(Params p, String key, String label, boolean whole, FieldErrors e, String errorField) {
        try {
            if (whole) return Util.parseWhole(p.get(key), label);
            return Util.parseAmount(p.get(key), label);
        } catch (InvalidInputException ex) {
            e.add(errorField, ex.getMessage());
            return 0;
        }
    }

    /** If the founder picked a different deal type, swaps in a new object of the right subclass. */
    private Campaign changeTypeIfNeeded(Campaign c, String newType) throws InvalidInputException {
        if (newType.isEmpty() || newType.equals(c.getType())) return c;
        if (!newType.equals("EQUITY") && !newType.equals("SAFE") && !newType.equals("REVENUE_SHARE")) {
            throw new InvalidInputException("Deal type must be Equity, SAFE or Revenue share.");
        }
        Campaign replacement = makeCampaign(newType, c.getId(), c.getFounderUsername());
        c.copyApplicationTo(replacement);
        for (int i = 0; i < campaignCount; i++) {
            if (campaigns[i] == c) campaigns[i] = replacement;
        }
        return replacement;
    }

    /** One open campaign per company, and at most 3 rejections in 6 months (by registration number). */
    private void checkCompanyRules(Campaign c, FieldErrors e) {
        if (c.getRegNo().isEmpty()) return;
        Campaign other = findOpenByRegNo(c.getRegNo(), c.getId());
        if (other != null) {
            e.add("regNo", "This company already has an open campaign (" + other.getId() + ", "
                    + other.getStatus() + "). One campaign at a time per company.");
        }
        if (countRecentRejections(c.getRegNo()) >= REJECTION_LIMIT) {
            e.add("regNo", "This company was rejected " + REJECTION_LIMIT + " times in the last "
                    + REJECTION_WINDOW_MONTHS + " months. It can apply again once the oldest rejection is "
                    + REJECTION_WINDOW_MONTHS + " months old.");
        }
    }

    // =====================================================================
    //  Founder: submit, launch, close early, withdraw
    // =====================================================================

    /** Checks all 5 steps again and the company rules, then sends the campaign for review. */
    public void submit(String founderUsername, String campaignId) throws CampaignStateException, InvalidInputException {
        Campaign c = findOwned(founderUsername, campaignId);
        requireStatus(c, Campaign.DRAFT, "submit");

        FieldErrors errors = new FieldErrors();
        int failingStep = ListingValidator.firstFailingStep(c, errors);
        if (failingStep == 0) {
            checkCompanyRules(c, errors);
            if (errors.hasErrors()) failingStep = 2;
        }
        if (failingStep > 0) {
            throw new InvalidInputException("STEP " + failingStep + ": Please fix step " + failingStep + " ("
                    + ListingValidator.STEP_NAMES[failingStep - 1] + ") before submitting:\n" + errors.toText());
        }
        c.setStatus(Campaign.PENDING);
        c.setSubmittedDate(PlatformClock.todayText());
        c.setRejectReason("");
        users.recordAgreement(founderUsername, LegalTexts.FOUNDER_DECLARATION_NAME);
    }

    /** The founder chooses when an APPROVED campaign goes LIVE. The deadline counts from today. */
    public void launch(String founderUsername, String campaignId) throws CampaignStateException {
        Campaign c = findOwned(founderUsername, campaignId);
        requireStatus(c, Campaign.APPROVED, "launch");
        LocalDate today = PlatformClock.today();
        c.setStatus(Campaign.LIVE);
        c.setLaunchDate(today.toString());
        c.setDeadline(today.plusDays(c.getDurationDays()).toString());
    }

    /** Once the minimum is reached, investors get a 2-day notice to cancel, then the campaign is FUNDED. */
    public void closeEarly(String founderUsername, String campaignId) throws CampaignStateException {
        Campaign c = findOwned(founderUsername, campaignId);
        requireStatus(c, Campaign.LIVE, "close early");
        if (c.getRaised() < c.getMinTarget()) {
            throw new CampaignStateException("You can only close early once the minimum target ("
                    + Util.money(c.getMinTarget()) + ") is reached. Raised so far: " + Util.money(c.getRaised()) + ".");
        }
        c.setStatus(Campaign.CLOSING);
        c.setNoticeEndDate(PlatformClock.today().plusDays(EARLY_CLOSE_NOTICE_DAYS).toString());
    }

    /** The founder can withdraw a draft, an approved or a live campaign. Everyone is refunded. */
    public void withdraw(String founderUsername, String campaignId) throws CampaignStateException {
        Campaign c = findOwned(founderUsername, campaignId);
        String s = c.getStatus();
        if (!s.equals(Campaign.DRAFT) && !s.equals(Campaign.APPROVED) && !s.equals(Campaign.LIVE)) {
            throw new CampaignStateException("A " + s + " campaign cannot be withdrawn.");
        }
        c.setStatus(Campaign.WITHDRAWN);
        investments.refundAll(c, "Campaign withdrawn by the founder");
    }

    // =====================================================================
    //  Admin: review, pause, resume, remove
    // =====================================================================

    /** Approve only when all 7 checklist items are ticked. Ticks and reviewer are saved. */
    public void approve(String adminUsername, String campaignId, boolean[] ticks)
            throws CampaignStateException, InvalidInputException {
        Campaign c = findOrThrow(campaignId);
        requireStatus(c, Campaign.PENDING, "approve");
        for (int i = 0; i < Campaign.CHECKLIST_SIZE; i++) c.setChecklistItem(i, ticks[i]);
        if (!c.isChecklistComplete()) {
            throw new InvalidInputException("Tick all 7 checklist items before approving. Not ticked: "
                    + firstUnticked(c) + ".");
        }
        c.setStatus(Campaign.APPROVED);
        c.setReviewer(adminUsername);
        c.setApprovedDate(PlatformClock.todayText());
    }

    /** Rejecting needs the failed checklist item and a reason. The campaign goes back to DRAFT. */
    public void reject(String adminUsername, String campaignId, boolean[] ticks, int failedItem, String reason)
            throws CampaignStateException, InvalidInputException {
        Campaign c = findOrThrow(campaignId);
        requireStatus(c, Campaign.PENDING, "reject");
        reason = Util.clean(reason);
        if (failedItem < 0 || failedItem >= Campaign.CHECKLIST_SIZE) {
            throw new InvalidInputException("Choose which checklist item failed.");
        }
        if (reason.length() < 10) {
            throw new InvalidInputException("Give a reason of at least 10 characters so the founder can fix it.");
        }
        for (int i = 0; i < Campaign.CHECKLIST_SIZE; i++) c.setChecklistItem(i, ticks[i]);
        String fullReason = LegalTexts.CHECKLIST[failedItem] + ": " + reason;
        c.setStatus(Campaign.DRAFT);
        c.setRejectReason(fullReason);
        c.setReviewer(adminUsername);
        c.setDeclarationAccepted(false);   // must be ticked again on the next submission
        addRejection(new Rejection(c.getRegNo(), c.getId(), PlatformClock.todayText(), fullReason, adminUsername));
    }

    /** LIVE or CLOSING (during the early-close notice) can be paused while the admin investigates. */
    public void pause(String campaignId, String note) throws CampaignStateException {
        Campaign c = findOrThrow(campaignId);
        if (!c.getStatus().equals(Campaign.LIVE) && !c.getStatus().equals(Campaign.CLOSING)) {
            throw new CampaignStateException("Only a LIVE or CLOSING campaign can be paused (this one is " + c.getStatus() + ").");
        }
        if (c.getStatus().equals(Campaign.CLOSING)) {
            note = note + " (early close cancelled: the founder can close early again after it resumes)";
            c.setNoticeEndDate("");
        }
        c.setStatus(Campaign.PAUSED);
        c.setAdminNote("Paused: " + Util.clean(note));
    }

    public void resume(String campaignId) throws CampaignStateException {
        Campaign c = findOrThrow(campaignId);
        requireStatus(c, Campaign.PAUSED, "resume");
        c.setStatus(Campaign.LIVE);
        c.setAdminNote("");
    }

    /**
     * Removes a LIVE, CLOSING or PAUSED campaign: every ACTIVE investment is refunded.
     * For fraud the founder's account is also suspended.
     */
    public void remove(String campaignId, String reason, boolean fraud) throws CampaignStateException, InvalidInputException {
        Campaign c = findOrThrow(campaignId);
        String s = c.getStatus();
        if (!s.equals(Campaign.LIVE) && !s.equals(Campaign.PAUSED) && !s.equals(Campaign.CLOSING)) {
            throw new CampaignStateException("Only a LIVE, CLOSING or PAUSED campaign can be removed (this one is " + s + ").");
        }
        reason = Util.clean(reason);
        if (reason.length() < 10) throw new InvalidInputException("Give a removal reason of at least 10 characters.");
        c.setStatus(Campaign.REMOVED);
        c.setAdminNote((fraud ? "Removed for fraud: " : "Removed: ") + reason);
        investments.refundAll(c, "Campaign removed by FundBridge");
        if (fraud) users.setActive(c.getFounderUsername(), false);
    }

    // =====================================================================
    //  Dates: deadlines, early close and approval expiry
    // =====================================================================

    /**
     * Runs after the admin advances the date (and when the program starts).
     * Returns one message for every campaign that changed.
     */
    public String[] processDates() {
        String[] messages = new String[campaignCount];
        int count = 0;
        LocalDate today = PlatformClock.today();

        for (int i = 0; i < campaignCount; i++) {
            Campaign c = campaigns[i];
            String s = c.getStatus();

            if (s.equals(Campaign.APPROVED) && !c.getApprovedDate().isEmpty()
                    && !today.isBefore(LocalDate.parse(c.getApprovedDate()).plusDays(APPROVAL_EXPIRY_DAYS))) {
                c.setStatus(Campaign.DRAFT);
                c.setDeclarationAccepted(false);
                c.setRejectReason("Approval expired: not launched within " + APPROVAL_EXPIRY_DAYS + " days. Please submit again.");
                messages[count] = c.getId() + " " + c.getCompany() + ": approval expired, back to DRAFT";
                count++;
            } else if (s.equals(Campaign.LIVE) && !today.isBefore(LocalDate.parse(c.getDeadline()))) {
                messages[count] = finishCampaign(c);
                count++;
            } else if (s.equals(Campaign.CLOSING) && !today.isBefore(LocalDate.parse(c.getNoticeEndDate()))) {
                messages[count] = finishCampaign(c);
                count++;
            }
        }
        return Util.shrink(messages, count);
    }

    /** All-or-nothing on the minimum target. */
    private String finishCampaign(Campaign c) {
        if (c.getRaised() >= c.getMinTarget()) {
            investments.issueAll(c);
            return c.getId() + " " + c.getCompany() + ": FUNDED with " + Util.money(c.getRaised())
                    + " (fee " + Util.money(c.getPlatformFee()) + ")";
        }
        c.setStatus(Campaign.FAILED);
        investments.refundAll(c, "Minimum target not reached");
        return c.getId() + " " + c.getCompany() + ": FAILED (raised " + Util.money(c.getRaised())
                + " of " + Util.money(c.getMinTarget()) + "), everyone refunded";
    }

    // =====================================================================
    //  Investor reports (Tier 2)
    // =====================================================================

    public void report(String investorUsername, String campaignId, String reason, String note)
            throws CampaignStateException, InvalidInputException {
        Campaign c = findOrThrow(campaignId);
        requireStatus(c, Campaign.LIVE, "report");
        if (users.findInvestor(investorUsername) == null) throw new InvalidInputException("Only investors can report a campaign.");
        for (int i = 0; i < reportCount; i++) {
            if (reports[i].getCampaignId().equals(campaignId) && reports[i].getInvestorUsername().equalsIgnoreCase(investorUsername)) {
                throw new InvalidInputException("You have already reported this campaign.");
            }
        }
        reason = Util.clean(reason);
        note = Util.clean(note);
        if (reason.isEmpty()) throw new InvalidInputException("Choose a reason for the report.");
        if (note.length() < 10) throw new InvalidInputException("Add a short explanation (at least 10 characters).");
        boolean invested = investments.hasInvested(investorUsername, campaignId);
        addReport(new CampaignReport(campaignId, investorUsername, PlatformClock.todayText(), reason + " - " + note, invested));
        c.setReportCount(c.getReportCount() + 1);
    }

    // =====================================================================
    //  Investor updates (founder news after launch)
    // =====================================================================

    public static final int UPDATE_TITLE_MAX = 80;
    public static final int UPDATE_BODY_MIN = 30;
    public static final int UPDATE_BODY_MAX = 1500;

    /** A founder posts news to investors on a campaign that has launched. */
    public Update postUpdate(String founderUsername, String campaignId, String title, String body)
            throws CampaignStateException, InvalidInputException {
        Campaign c = findOwned(founderUsername, campaignId);
        String s = c.getStatus();
        if (s.equals(Campaign.DRAFT) || s.equals(Campaign.PENDING) || s.equals(Campaign.APPROVED)) {
            throw new CampaignStateException("Updates can be posted once the campaign has launched (this one is " + s + ").");
        }
        title = Util.clean(title);
        body = Util.clean(body);
        if (title.length() < 5 || title.length() > UPDATE_TITLE_MAX) {
            throw new InvalidInputException("Title must be 5 to " + UPDATE_TITLE_MAX + " characters.");
        }
        if (body.length() < UPDATE_BODY_MIN || body.length() > UPDATE_BODY_MAX) {
            throw new InvalidInputException("The update must be " + UPDATE_BODY_MIN + " to " + UPDATE_BODY_MAX
                    + " characters (now " + body.length() + ").");
        }
        Update u = new Update(Util.nextId("U", nextUpdateNumber), c.getId(), founderUsername, PlatformClock.todayText(), title, body);
        addUpdate(u);
        return u;
    }

    /** Updates for one campaign, newest first. */
    public Update[] getUpdates(String campaignId) {
        Update[] result = new Update[updateCount];
        int n = 0;
        for (int i = updateCount - 1; i >= 0; i--) {
            if (updates[i].getCampaignId().equals(campaignId)) {
                result[n] = updates[i];
                n++;
            }
        }
        Update[] exact = new Update[n];
        for (int i = 0; i < n; i++) exact[i] = result[i];
        return exact;
    }

    public void addUpdate(Update u) {
        if (updateCount == updates.length) {
            Update[] bigger = new Update[updates.length * 2];
            for (int i = 0; i < updateCount; i++) bigger[i] = updates[i];
            updates = bigger;
        }
        updates[updateCount] = u;
        updateCount++;
        try {
            int number = Integer.parseInt(u.getId().substring(1));
            if (number >= nextUpdateNumber) nextUpdateNumber = number + 1;
        } catch (NumberFormatException e) {
            // ids that are not U + number do not affect the counter
        }
    }

    public int getUpdateCount() { return updateCount; }
    public Update getUpdate(int i) { return updates[i]; }

    // =====================================================================
    //  Finding campaigns
    // =====================================================================

    public Campaign find(String id) {
        for (int i = 0; i < campaignCount; i++) {
            if (campaigns[i].getId().equalsIgnoreCase(id)) return campaigns[i];
        }
        return null;
    }

    public Campaign findOrThrow(String id) throws CampaignStateException {
        Campaign c = find(id);
        if (c == null) throw new CampaignStateException("No campaign with id " + id + ".");
        return c;
    }

    /** Finds a campaign and checks that this founder owns it. */
    public Campaign findOwned(String founderUsername, String id) throws CampaignStateException {
        Campaign c = findOrThrow(id);
        if (!c.getFounderUsername().equalsIgnoreCase(founderUsername)) {
            throw new CampaignStateException("Campaign " + id + " belongs to another founder.");
        }
        return c;
    }

    /**
     * Finds an older open campaign for the same company. Only an older one blocks, so two
     * drafts never block each other forever (ids are C001, C002... so compareTo gives the order).
     */
    private Campaign findOpenByRegNo(String regNo, String thisId) {
        for (int i = 0; i < campaignCount; i++) {
            Campaign c = campaigns[i];
            boolean older = c.getId().compareTo(thisId) < 0;
            if (older && c.getRegNo().equalsIgnoreCase(regNo) && c.isOpen()) return c;
        }
        return null;
    }

    public int countRecentRejections(String regNo) {
        LocalDate windowStart = PlatformClock.today().minusMonths(REJECTION_WINDOW_MONTHS);
        int n = 0;
        for (int i = 0; i < rejectionCount; i++) {
            Rejection r = rejections[i];
            if (r.getRegNo().equalsIgnoreCase(regNo) && LocalDate.parse(r.getDate()).isAfter(windowStart)) n++;
        }
        return n;
    }

    /** Past rejections of a company, shown to the admin on the review screen. */
    public Rejection[] getRejectionsFor(String regNo) {
        Rejection[] result = new Rejection[rejectionCount];
        int n = 0;
        for (int i = 0; i < rejectionCount; i++) {
            if (rejections[i].getRegNo().equalsIgnoreCase(regNo)) {
                result[n] = rejections[i];
                n++;
            }
        }
        Rejection[] exact = new Rejection[n];
        for (int i = 0; i < n; i++) exact[i] = result[i];
        return exact;
    }

    public CampaignReport[] getReportsFor(String campaignId) {
        CampaignReport[] result = new CampaignReport[reportCount];
        int n = 0;
        for (int i = 0; i < reportCount; i++) {
            if (reports[i].getCampaignId().equals(campaignId)) {
                result[n] = reports[i];
                n++;
            }
        }
        CampaignReport[] exact = new CampaignReport[n];
        for (int i = 0; i < n; i++) exact[i] = result[i];
        return exact;
    }

    /** A founder's past and current public campaigns (track record shown on campaign pages). */
    public Campaign[] getTrackRecord(String founderUsername, String exceptId) {
        Campaign[] result = new Campaign[campaignCount];
        int n = 0;
        for (int i = 0; i < campaignCount; i++) {
            Campaign c = campaigns[i];
            String s = c.getStatus();
            boolean isPublic = !s.equals(Campaign.DRAFT) && !s.equals(Campaign.PENDING) && !s.equals(Campaign.APPROVED);
            if (isPublic && !c.getId().equals(exceptId) && c.getFounderUsername().equalsIgnoreCase(founderUsername)) {
                result[n] = c;
                n++;
            }
        }
        return shrink(result, n);
    }

    /** A founder's own campaigns. */
    public Campaign[] getByFounder(String founderUsername) {
        Campaign[] result = new Campaign[campaignCount];
        int n = 0;
        for (int i = 0; i < campaignCount; i++) {
            if (campaigns[i].getFounderUsername().equalsIgnoreCase(founderUsername)) {
                result[n] = campaigns[i];
                n++;
            }
        }
        return shrink(result, n);
    }

    public Campaign[] getByStatus(String status) {
        Campaign[] result = new Campaign[campaignCount];
        int n = 0;
        for (int i = 0; i < campaignCount; i++) {
            if (campaigns[i].getStatus().equals(status)) {
                result[n] = campaigns[i];
                n++;
            }
        }
        return shrink(result, n);
    }

    /** Investor dashboard: LIVE and CLOSING campaigns, filtered by search text and sector. */
    public Campaign[] searchListed(String text, String sector) {
        text = Util.clean(text).toLowerCase();
        sector = Util.clean(sector);
        Campaign[] result = new Campaign[campaignCount];
        int n = 0;
        for (int i = 0; i < campaignCount; i++) {
            Campaign c = campaigns[i];
            boolean listed = c.getStatus().equals(Campaign.LIVE) || c.getStatus().equals(Campaign.CLOSING);
            boolean sectorOk = sector.isEmpty() || sector.equals("All") || c.getSector().equals(sector);
            boolean textOk = matchesSearch(c, text);
            if (listed && sectorOk && textOk) {
                result[n] = c;
                n++;
            }
        }
        return shrink(result, n);
    }

    /** Search text matches the campaign ID (C002), company name or tagline. Text must already be lower case. */
    public boolean matchesSearch(Campaign c, String text) {
        return text.isEmpty() || c.getId().toLowerCase().equals(text)
                || c.getCompany().toLowerCase().indexOf(text) >= 0
                || c.getTagline().toLowerCase().indexOf(text) >= 0;
    }

    /**
     * A finished campaign (funded, exited or shut down) whose ID was typed into the search box.
     * Browse only lists live campaigns, so this lets an investor jump straight to e.g. C002.
     * Returns null if the text is not such an ID.
     */
    public Campaign findFinishedById(String text) {
        Campaign c = find(Util.clean(text));
        if (c == null) return null;
        String s = c.getStatus();
        if (s.equals(Campaign.FUNDED) || s.equals(Campaign.EXITED) || s.equals(Campaign.SHUT_DOWN)) return c;
        return null;
    }

    private Campaign[] shrink(Campaign[] items, int n) {
        Campaign[] exact = new Campaign[n];
        for (int i = 0; i < n; i++) exact[i] = items[i];
        return exact;
    }

    private void requireStatus(Campaign c, String needed, String action) throws CampaignStateException {
        if (!c.getStatus().equals(needed)) {
            throw new CampaignStateException("Cannot " + action + " campaign " + c.getId() + ": it is "
                    + c.getStatus() + " (must be " + needed + ").");
        }
    }

    private String firstUnticked(Campaign c) {
        for (int i = 0; i < Campaign.CHECKLIST_SIZE; i++) {
            if (!c.getChecklistItem(i)) return LegalTexts.CHECKLIST[i];
        }
        return "none";
    }

    // =====================================================================
    //  Adding (also used by FileManager when loading)
    // =====================================================================

    public void addCampaign(Campaign c) {
        if (campaignCount == campaigns.length) {
            Campaign[] bigger = new Campaign[campaigns.length * 2];
            for (int i = 0; i < campaignCount; i++) bigger[i] = campaigns[i];
            campaigns = bigger;
        }
        campaigns[campaignCount] = c;
        campaignCount++;
        // keep the next id above every id seen, e.g. after loading C007 the next is C008
        try {
            int number = Integer.parseInt(c.getId().substring(1));
            if (number >= nextNumber) nextNumber = number + 1;
        } catch (NumberFormatException e) {
            // ids that are not C + number do not affect the counter
        }
    }

    public void addRejection(Rejection r) {
        if (rejectionCount == rejections.length) {
            Rejection[] bigger = new Rejection[rejections.length * 2];
            for (int i = 0; i < rejectionCount; i++) bigger[i] = rejections[i];
            rejections = bigger;
        }
        rejections[rejectionCount] = r;
        rejectionCount++;
    }

    public void addReport(CampaignReport r) {
        if (reportCount == reports.length) {
            CampaignReport[] bigger = new CampaignReport[reports.length * 2];
            for (int i = 0; i < reportCount; i++) bigger[i] = reports[i];
            reports = bigger;
        }
        reports[reportCount] = r;
        reportCount++;
    }

    public int getCampaignCount() { return campaignCount; }
    public Campaign getCampaign(int i) { return campaigns[i]; }
    public int getRejectionCount() { return rejectionCount; }
    public Rejection getRejection(int i) { return rejections[i]; }
    public int getReportCount() { return reportCount; }
    public CampaignReport getReport(int i) { return reports[i]; }
}
