import java.io.IOException;

/**
 * Answers every request from the web pages (/api/<name>) by calling the managers.
 * The pages only display what this returns; every rule and calculation runs in Java.
 *
 * Traced example for the report (section 3.5): the Invest button sends
 * /api/invest -> Server -> ApiHandler.invest() -> InvestmentManager.invest()
 * -> FileManager.saveAll() -> JSON reply -> the page shows the updated wallet.
 */
public class ApiHandler {
    private UserManager users;
    private WalletManager wallets;
    private CampaignManager campaigns;
    private InvestmentManager investments;
    private MarketManager market;
    private FileManager files;
    private ReportGenerator reports;

    // Logged-in sessions: token[i] belongs to username[i] (plain arrays, no Collections)
    private String[] sessionTokens = new String[50];
    private String[] sessionUsers = new String[50];
    private int sessionCount = 0;

    /** Only one request at a time may read or change the data (the slow AI call runs outside). */
    private final Object lock = new Object();

    public ApiHandler(UserManager users, WalletManager wallets, CampaignManager campaigns,
                      InvestmentManager investments, MarketManager market, FileManager files, ReportGenerator reports) {
        this.users = users;
        this.wallets = wallets;
        this.campaigns = campaigns;
        this.investments = investments;
        this.market = market;
        this.files = files;
        this.reports = reports;
    }

    // =====================================================================
    //  Entry point: one method per custom exception, so each one is caught here
    // =====================================================================

    public String handle(String name, Params p, String token) {
        try {
            if (isAICall(name)) return handleAI(name, p, token);
            synchronized (lock) {
                return route(name, p, token);
            }
        } catch (InvalidInputException e) {
            return error("InvalidInputException", e.getMessage());
        } catch (AuthenticationException e) {
            return error("AuthenticationException", e.getMessage());
        } catch (InvestmentLimitException e) {
            return error("InvestmentLimitException", e.getMessage());
        } catch (CampaignStateException e) {
            return error("CampaignStateException", e.getMessage());
        } catch (InsufficientFundsException e) {
            return error("InsufficientFundsException", e.getMessage());
        } catch (AIServiceException e) {
            return new Json().add("ok", false).add("exception", "AIServiceException")
                    .add("error", AIFeatures.UNAVAILABLE).add("detail", e.getMessage()).toString();
        } catch (IOException e) {
            return error("IOException", "Could not save the data files: " + e.getMessage());
        } catch (RuntimeException e) {
            // A bug should never crash the server: show it and keep running
            e.printStackTrace();
            return error(e.getClass().getSimpleName(), "Something went wrong: " + e.getMessage());
        }
    }

    private String error(String exception, String message) {
        return new Json().add("ok", false).add("exception", exception).add("error", message).toString();
    }

    private String ok() {
        return new Json().add("ok", true).toString();
    }

    // =====================================================================
    //  Routing
    // =====================================================================

    private String route(String name, Params p, String token) throws InvalidInputException, AuthenticationException,
            InvestmentLimitException, CampaignStateException, InsufficientFundsException, IOException {
        // ---- No login needed ----
        if (name.equals("login")) return login(p);
        if (name.equals("register")) return register(p);
        if (name.equals("legal")) return legal();

        User me = currentUser(token);
        if (name.equals("me")) return new Json().add("ok", true).addRaw("user", userJson(me)).toString();
        if (name.equals("logout")) return logout(token);
        if (name.equals("campaign")) return campaignPage(me, p.get("id"));

        // ---- Founder ----
        if (name.equals("myCampaigns")) return myCampaigns(founder(me));
        if (name.equals("newCampaign")) {
            Campaign c = campaigns.createDraft(founder(me).getUsername());
            return saved(new Json().add("ok", true).add("id", c.getId()));
        }
        if (name.equals("saveStep")) return saveStep(founder(me), p);
        if (name.equals("submit")) {
            try {
                campaigns.submit(founder(me).getUsername(), p.get("id"));
            } catch (InvalidInputException e) {
                return submitErrors(founder(me), p.get("id"), e);
            }
            return saved(new Json().add("ok", true).add("message", "Submitted for review."));
        }
        if (name.equals("launch")) {
            campaigns.launch(founder(me).getUsername(), p.get("id"));
            return saved(new Json().add("ok", true).add("message", "Your campaign is LIVE."));
        }
        if (name.equals("closeEarly")) {
            campaigns.closeEarly(founder(me).getUsername(), p.get("id"));
            return saved(new Json().add("ok", true).add("message",
                    "Closing early: investors have a 2-day notice period to cancel, then the campaign is FUNDED."));
        }
        if (name.equals("withdraw")) {
            campaigns.withdraw(founder(me).getUsername(), p.get("id"));
            return saved(new Json().add("ok", true).add("message", "Campaign withdrawn. Every investor has been refunded."));
        }
        if (name.equals("postUpdate")) {
            Update u = campaigns.postUpdate(founder(me).getUsername(), p.get("id"), p.get("title"), p.get("body"));
            return saved(new Json().add("ok", true).add("message", "Update posted. Investors will see it on the campaign page and in their wallet."));
        }
        if (name.equals("payMonth")) {
            Campaign c = campaigns.findOwned(founder(me).getUsername(), p.get("id"));
            String msg = investments.payMonth(c.getId(), p.get("revenue"));
            return saved(new Json().add("ok", true).add("message", msg));
        }
        if (name.equals("campaignReport")) {
            Campaign c = campaigns.findOrThrow(p.get("id"));
            if (!(me instanceof Admin) && !c.getFounderUsername().equalsIgnoreCase(me.getUsername())) {
                throw new AuthenticationException("Only the founder or an admin can save this report.");
            }
            return new Json().add("ok", true).add("message", "Saved to " + reports.campaignReport(c.getId())).toString();
        }

        // ---- Investor ----
        if (name.equals("listings")) return listings(me, p);
        if (name.equals("quote")) {
            String text = investments.quote(investor(me).getUsername(), p.get("id"), p.get("amount"));
            Json reply = new Json().add("ok", true).add("quote", text);
            Campaign c = campaigns.findOrThrow(p.get("id"));
            if (c instanceof SAFECampaign) {
                SAFECampaign safe = (SAFECampaign) c;
                double cost = c.calculateCost(Util.round2(Util.parseAmount(p.get("amount"), "Amount")));
                String[][] rows = safe.scenarioRows(cost);
                String[] items = new String[rows.length];
                for (int i = 0; i < rows.length; i++) items[i] = Json.stringArray(rows[i]);
                reply.addRaw("safe", new Json().add("intro", safe.scenarioIntro(cost))
                        .addRaw("headings", Json.stringArray(SAFECampaign.SCENARIO_HEADINGS))
                        .addRaw("rows", Json.array(items)).add("note", SAFECampaign.SCENARIO_NOTE).toString());
            }
            return reply.toString();
        }
        if (name.equals("invest")) {
            Investment inv = investments.invest(investor(me).getUsername(), p.get("id"), p.get("amount"), p.isTicked("risk"));
            Campaign c = campaigns.find(inv.getCampaignId());
            return saved(new Json().add("ok", true).add("message", "Invested " + Util.money(inv.getAmount()) + " in "
                    + c.getCompany() + ": " + c.describeHolding(inv) + ". The money is held in escrow until the deadline."));
        }
        if (name.equals("cancel")) {
            investments.cancel(investor(me).getUsername(), p.get("investmentId"));
            return saved(new Json().add("ok", true).add("message", "Investment cancelled. The money is back in Available."));
        }
        if (name.equals("wallet")) return wallet(investor(me));
        if (name.equals("deposit")) {
            wallets.deposit(investor(me).getUsername(), p.get("amount"));
            return saved(new Json().add("ok", true).add("message", "Demo funds added."));
        }
        if (name.equals("walletReport")) {
            String path = reports.walletReport(investor(me).getUsername());
            return new Json().add("ok", true).add("message", "Saved to " + path).toString();
        }
        if (name.equals("sellShares")) {
            Listing l = market.list(investor(me).getUsername(), p.get("id"), p.get("shares"), p.get("price"));
            return saved(new Json().add("ok", true).add("message", "Listed " + l.getShares() + " shares at "
                    + Util.money(l.getPricePerShare()) + " each. Other investors can now buy them."));
        }
        if (name.equals("cancelListing")) {
            market.cancel(investor(me).getUsername(), p.get("listingId"));
            return saved(new Json().add("ok", true).add("message", "Listing cancelled."));
        }
        if (name.equals("buyShares")) {
            Trade t = market.buy(investor(me).getUsername(), p.get("listingId"), p.get("shares"));
            Campaign c = campaigns.find(t.getCampaignId());
            return saved(new Json().add("ok", true).add("message", "Bought " + t.getShares() + " shares of " + c.getCompany()
                    + " for " + Util.money(t.getTotal()) + ". They are in your wallet."));
        }
        if (name.equals("reportCampaign")) {
            campaigns.report(investor(me).getUsername(), p.get("id"), p.get("reason"), p.get("note"));
            return saved(new Json().add("ok", true).add("message", "Thank you. The report has been sent to the FundBridge admin."));
        }

        // ---- Admin ----
        if (name.equals("adminData")) return adminData(admin(me));
        if (name.equals("review")) return reviewData(admin(me), p.get("id"));
        if (name.equals("approve")) {
            campaigns.approve(admin(me).getUsername(), p.get("id"), readTicks(p));
            return saved(new Json().add("ok", true).add("message", "Approved. The founder can now launch it."));
        }
        if (name.equals("reject")) {
            int item = -1;
            try {
                item = Integer.parseInt(p.get("failedItem"));
            } catch (NumberFormatException e) {
                throw new InvalidInputException("Choose which checklist item failed.");
            }
            campaigns.reject(admin(me).getUsername(), p.get("id"), readTicks(p), item, p.get("reason"));
            return saved(new Json().add("ok", true).add("message", "Rejected. The application is back with the founder."));
        }
        if (name.equals("pause")) {
            admin(me);
            campaigns.pause(p.get("id"), p.get("note"));
            return saved(new Json().add("ok", true).add("message", "Campaign paused."));
        }
        if (name.equals("resume")) {
            admin(me);
            campaigns.resume(p.get("id"));
            return saved(new Json().add("ok", true).add("message", "Campaign resumed."));
        }
        if (name.equals("remove")) {
            admin(me);
            campaigns.remove(p.get("id"), p.get("reason"), p.isTicked("fraud"));
            return saved(new Json().add("ok", true).add("message", "Campaign removed and every investor refunded."));
        }
        if (name.equals("setActive")) {
            admin(me);
            users.setActive(p.get("username"), p.isTicked("active"));
            return saved(new Json().add("ok", true));
        }
        if (name.equals("setVerification")) {
            admin(me);
            users.setVerification(p.get("username"), p.get("level"));
            return saved(new Json().add("ok", true));
        }
        if (name.equals("advanceDate")) {
            admin(me);
            PlatformClock.advanceDays(Util.parseWhole(p.get("days"), "Days"));
            String[] changes = campaigns.processDates();
            return saved(new Json().add("ok", true).add("today", PlatformClock.todayText())
                    .addRaw("changes", Json.stringArray(changes)));
        }
        if (name.equals("recordExit")) {
            admin(me);
            String msg = investments.recordExit(p.get("id"), p.get("valuation"), p.isTicked("shutDown"));
            return saved(new Json().add("ok", true).add("message", msg));
        }
        if (name.equals("platformReport")) {
            admin(me);
            return new Json().add("ok", true).add("message", "Saved to " + reports.platformReport()).toString();
        }

        throw new InvalidInputException("Unknown request: " + name);
    }

    /** Saves every file after a change, then returns the reply. */
    private String saved(Json reply) throws IOException {
        files.saveAll();
        return reply.toString();
    }

    // =====================================================================
    //  Login, register, sessions
    // =====================================================================

    private String login(Params p) throws AuthenticationException {
        User user = users.login(p.get("username"), p.get("password"));
        String token = newToken();
        addSession(token, user.getUsername());
        return new Json().add("ok", true).add("token", token).addRaw("user", userJson(user)).toString();
    }

    private String register(Params p) throws InvalidInputException, IOException {
        users.register(p.get("role"), p.get("username"), p.get("password"), p.get("fullName"),
                p.get("investorType"), p.get("income"), p.isTicked("terms"));
        return saved(new Json().add("ok", true).add("message", "Account created. You can log in now."));
    }

    private String logout(String token) {
        for (int i = 0; i < sessionCount; i++) {
            if (sessionTokens[i].equals(token)) sessionTokens[i] = "";
        }
        return ok();
    }

    /** A random 24-character token for the logged-in browser. */
    private String newToken() {
        String chars = "abcdefghijklmnopqrstuvwxyz0123456789";
        String token = "";
        for (int i = 0; i < 24; i++) token += chars.charAt((int) (Math.random() * chars.length()));
        return token;
    }

    private void addSession(String token, String username) {
        if (sessionCount == sessionTokens.length) {
            String[] t = new String[sessionTokens.length * 2];
            String[] u = new String[sessionTokens.length * 2];
            for (int i = 0; i < sessionCount; i++) {
                t[i] = sessionTokens[i];
                u[i] = sessionUsers[i];
            }
            sessionTokens = t;
            sessionUsers = u;
        }
        sessionTokens[sessionCount] = token;
        sessionUsers[sessionCount] = username;
        sessionCount++;
    }

    /** The logged-in user for this token. Suspended users are logged out at once. */
    private User currentUser(String token) throws AuthenticationException {
        if (token != null && !token.isEmpty()) {
            for (int i = 0; i < sessionCount; i++) {
                if (sessionTokens[i].equals(token)) {
                    User user = users.find(sessionUsers[i]);
                    if (user != null && user.isActive()) return user;
                    if (user != null) throw new AuthenticationException("This account is suspended. Contact the FundBridge admin.");
                }
            }
        }
        throw new AuthenticationException("Please log in again.");
    }

    private Founder founder(User u) throws AuthenticationException {
        if (u instanceof Founder) return (Founder) u;
        throw new AuthenticationException("Only founders can do this.");
    }

    private Investor investor(User u) throws AuthenticationException {
        if (u instanceof Investor) return (Investor) u;
        throw new AuthenticationException("Only investors can do this.");
    }

    private Admin admin(User u) throws AuthenticationException {
        if (u instanceof Admin) return (Admin) u;
        throw new AuthenticationException("Only the admin can do this.");
    }

    // =====================================================================
    //  Founder pages
    // =====================================================================

    private String myCampaigns(Founder f) {
        Campaign[] list = campaigns.getByFounder(f.getUsername());
        String[] items = new String[list.length];
        for (int i = 0; i < list.length; i++) items[i] = cardJson(list[i], true);
        return new Json().add("ok", true).addRaw("campaigns", Json.array(items)).toString();
    }

    private String saveStep(Founder f, Params p) throws InvalidInputException, CampaignStateException, IOException {
        int step = Util.parseWhole(p.get("step"), "Step");
        FieldErrors errors = campaigns.saveStep(f.getUsername(), p.get("id"), step, p);
        files.saveAll();
        Campaign c = campaigns.find(p.get("id"));
        return new Json().add("ok", true).add("valid", !errors.hasErrors())
                .addRaw("fields", fieldsJson(errors)).addRaw("campaign", detailJson(c, true)).toString();
    }

    /** Submit failed: tell the page which step to jump to and every field error on it. */
    private String submitErrors(Founder f, String id, InvalidInputException e) throws CampaignStateException {
        Campaign c = campaigns.findOwned(f.getUsername(), id);
        FieldErrors errors = new FieldErrors();
        int step = ListingValidator.firstFailingStep(c, errors);
        if (step == 0) step = 2;   // the company rules (open campaign or rejection limit) are on step 2
        return new Json().add("ok", false).add("exception", "InvalidInputException").add("error", e.getMessage())
                .add("step", step).addRaw("fields", fieldsJson(errors)).toString();
    }

    private String fieldsJson(FieldErrors e) {
        String[] items = new String[e.getCount()];
        for (int i = 0; i < e.getCount(); i++) {
            items[i] = new Json().add("field", e.getField(i)).add("message", e.getMessage(i)).toString();
        }
        return Json.array(items);
    }

    // =====================================================================
    //  Investor pages
    // =====================================================================

    /** Browse page: investors and founders both see the listed campaigns (founders read-only). */
    private String listings(User me, Params p) {
        Campaign[] list = campaigns.searchListed(p.get("search"), p.get("sector"));
        String[] items = new String[list.length];
        for (int i = 0; i < list.length; i++) items[i] = cardJson(list[i], false);
        Json j = new Json().add("ok", true).addRaw("campaigns", Json.array(items))
                .addRaw("forSale", Json.array(sharesForSale(p.get("search"), p.get("sector"))));
        Campaign exact = campaigns.findFinishedById(p.get("search"));
        if (exact != null) j.addRaw("idMatch", cardJson(exact, false));
        if (me instanceof Investor) j.add("available", wallets.getAvailable(me.getUsername()));
        return j.toString();
    }

    /**
     * The "Shares for sale" section on Browse: every funded equity company that has open
     * listings, with how many shares are for sale, the cheapest asking price and the last trade price.
     * Uses the same search text and sector filter as the live campaigns.
     */
    private String[] sharesForSale(String search, String sector) {
        String text = Util.clean(search).toLowerCase();
        sector = Util.clean(sector);
        Campaign[] funded = campaigns.getByStatus(Campaign.FUNDED);
        String[] rows = new String[funded.length];
        int n = 0;
        for (int i = 0; i < funded.length; i++) {
            Campaign c = funded[i];
            if (!(c instanceof EquityCampaign) || !market.isTradeable(c)) continue;
            if (!campaigns.matchesSearch(c, text)) continue;
            if (!sector.isEmpty() && !sector.equals("All") && !c.getSector().equals(sector)) continue;

            Listing[] open = market.getOpenListings(c.getId());
            if (open.length == 0) continue;
            int shares = 0;
            double lowest = open[0].getPricePerShare();
            for (int k = 0; k < open.length; k++) {
                shares += open[k].getRemaining();
                if (open[k].getPricePerShare() < lowest) lowest = open[k].getPricePerShare();
            }
            EquityCampaign e = (EquityCampaign) c;
            rows[n] = new Json().add("id", c.getId()).add("company", c.getCompany()).add("sector", c.getSector())
                    .add("listings", open.length).add("shares", shares)
                    .add("lowestPrice", lowest).add("lastPrice", market.getLastPrice(e))
                    .add("campaignPrice", e.getPricePerShare()).toString();
            n++;
        }
        String[] exact = new String[n];
        for (int i = 0; i < n; i++) exact[i] = rows[i];
        return exact;
    }

    /** The analytical wallet: balances, per-holding numbers and portfolio totals, all worked out in Java. */
    private String wallet(Investor inv) {
        String u = inv.getUsername();
        Portfolio pf = new Portfolio(u, campaigns, investments, market);

        String[] h = new String[pf.getCount()];
        for (int i = 0; i < pf.getCount(); i++) h[i] = holdingJson(pf.getHolding(i));

        Transaction[] history = wallets.getHistory(u);
        String[] t = new String[history.length];
        for (int i = 0; i < history.length; i++) {
            Transaction x = history[i];
            t[i] = new Json().add("id", x.getId()).add("date", x.getDate()).add("type", x.getType())
                    .add("amount", x.getAmount()).add("campaignId", x.getCampaignId()).add("note", x.getNote()).toString();
        }

        String[] types = new String[pf.getTypeCount()];
        for (int i = 0; i < types.length; i++) {
            types[i] = new Json().add("name", pf.getTypeName(i)).add("value", pf.getTypeValue(i)).toString();
        }
        String[] sectors = new String[pf.getSectorCount()];
        for (int i = 0; i < sectors.length; i++) {
            sectors[i] = new Json().add("name", pf.getSectorName(i)).add("value", pf.getSectorValue(i)).toString();
        }

        Listing[] mine = market.getListingsBy(u);
        String[] ls = new String[mine.length];
        for (int i = 0; i < mine.length; i++) ls[i] = listingJson(mine[i], u);

        Json j = new Json().add("ok", true)
                .add("available", wallets.getAvailable(u))
                .add("held", investments.getHeldTotal(u))
                .add("invested", investments.getInvestedTotal(u))
                .add("type", inv.getTypeLabel())
                .add("totalPutIn", pf.getTotalPutIn()).add("cashReturned", pf.getCashReturned())
                .add("currentValue", pf.getCurrentValue()).add("netGain", pf.getNetGain())
                .add("netGainPercent", pf.getNetGainPercent())
                .add("realisedGain", pf.getRealisedGain()).add("unrealisedGain", pf.getUnrealisedGain())
                .addRaw("byType", Json.array(types)).addRaw("bySector", Json.array(sectors))
                .addRaw("holdings", Json.array(h))
                .addRaw("listings", Json.array(ls))
                .addRaw("news", updatesJson(newsFor(u), 6))
                .addRaw("history", Json.array(t));
        if (inv instanceof RetailInvestor) {
            j.add("yearlyLimit", inv.getYearlyLimit()).add("usedThisYear", investments.investedLast12Months(u));
        }
        return j.toString();
    }

    /** One row of the analytical wallet. */
    private String holdingJson(HoldingStats h) {
        Investment x = h.investment;
        Campaign c = h.campaign;
        boolean canCancel = x.getStatus().equals(Investment.ACTIVE)
                && (c.getStatus().equals(Campaign.CLOSING)
                || (c.getStatus().equals(Campaign.LIVE) && c.getDaysLeft(PlatformClock.today()) > InvestmentManager.CANCEL_CUTOFF_DAYS));
        boolean canSell = x.getStatus().equals(Investment.ISSUED) && market.isTradeable(c);
        Json j = new Json().add("id", x.getId()).add("campaignId", c.getId()).add("company", c.getCompany())
                .add("sector", c.getSector()).add("type", c.getType()).add("campaignStatus", c.getStatus())
                .add("status", x.getStatus()).add("origin", x.getOrigin()).add("date", x.getDate())
                .add("holding", c.describeHolding(x))
                .add("cost", h.cost).add("cashReturned", h.cashReturned).add("currentValue", h.currentValue)
                .add("gain", h.gain).add("gainPercent", h.gainPercent)
                .add("canCancel", canCancel).add("canSell", canSell)
                .add("unlockDate", market.getUnlockDate(c));
        if (c instanceof EquityCampaign) {
            j.add("shares", h.shares).add("ownershipPercent", h.ownershipPercent)
             .add("pricePaid", h.pricePaid).add("currentPrice", h.currentPrice)
             .add("listedShares", market.sharesListed(x.getInvestorUsername(), c.getId()));
        } else if (c instanceof SAFECampaign) {
            j.add("safeCap", h.safeCap).add("ownershipAtCap", h.ownershipAtCap);
        } else {
            j.add("repaymentCap", h.repaymentCap).add("stillOwed", h.stillOwed).add("repaidPercent", h.repaidPercent)
             .add("revenuePoolPercent", h.revenuePoolPercent).add("estimatedMonthly", h.estimatedMonthly);
        }
        return j.toString();
    }

    private String listingJson(Listing l, String viewer) {
        Campaign c = campaigns.find(l.getCampaignId());
        return new Json().add("id", l.getId()).add("campaignId", l.getCampaignId())
                .add("company", c == null ? "" : c.getCompany())
                .add("shares", l.getShares()).add("remaining", l.getRemaining()).add("price", l.getPricePerShare())
                .add("total", Util.round2(l.getRemaining() * l.getPricePerShare()))
                .add("date", l.getDate()).add("status", l.getStatus())
                .add("mine", l.getSellerUsername().equalsIgnoreCase(viewer)).toString();
    }

    // =====================================================================
    //  Campaign page (everyone, with role checks)
    // =====================================================================

    private String campaignPage(User me, String id) throws CampaignStateException, AuthenticationException {
        Campaign c = campaigns.findOrThrow(id);
        boolean owner = c.getFounderUsername().equalsIgnoreCase(me.getUsername());
        String s = c.getStatus();
        boolean notPublic = s.equals(Campaign.DRAFT) || s.equals(Campaign.PENDING) || s.equals(Campaign.APPROVED);
        if (notPublic && !owner && !(me instanceof Admin)) {
            throw new AuthenticationException("This campaign is not public yet.");
        }
        Json j = new Json().add("ok", true).addRaw("campaign", detailJson(c, owner || me instanceof Admin));
        boolean showCapTable = s.equals(Campaign.FUNDED) || owner || me instanceof Admin;
        j.addRaw("capTable", capTableJson(showCapTable ? reports.capTableRows(c) : new String[0][0]));
        if (me instanceof Investor) {
            j.add("available", wallets.getAvailable(me.getUsername()))
             .add("alreadyReported", alreadyReported(me.getUsername(), c.getId()))
             .add("myInvestment", investmentsTotalIn(me.getUsername(), c.getId()));
        }
        j.addRaw("trackRecord", trackRecordJson(c));
        j.addRaw("updates", updatesJson(campaigns.getUpdates(c.getId()), 20));
        if (c instanceof EquityCampaign) j.addRaw("market", marketJson((EquityCampaign) c, me));
        return j.toString();
    }

    /** [["Holder","Shares","Owned"],["Dev Kumar","1,500,000","98.613%"],...] */
    private String capTableJson(String[][] rows) {
        String[] items = new String[rows.length];
        for (int i = 0; i < rows.length; i++) items[i] = Json.stringArray(rows[i]);
        return Json.array(items);
    }

    /** Founder updates, newest first, at most max of them. */
    private String updatesJson(Update[] list, int max) {
        int n = Math.min(max, list.length);
        String[] items = new String[n];
        for (int i = 0; i < n; i++) {
            Campaign c = campaigns.find(list[i].getCampaignId());
            items[i] = new Json().add("id", list[i].getId()).add("campaignId", list[i].getCampaignId())
                    .add("company", c == null ? "" : c.getCompany()).add("date", list[i].getDate())
                    .add("title", list[i].getTitle()).add("body", list[i].getBody()).toString();
        }
        return Json.array(items);
    }

    /** Updates from every company this investor holds, newest first (wallet news feed). */
    private Update[] newsFor(String username) {
        Investment[] mine = investments.getHoldings(username);
        Update[] all = new Update[campaigns.getUpdateCount()];
        int n = 0;
        for (int i = campaigns.getUpdateCount() - 1; i >= 0; i--) {
            Update u = campaigns.getUpdate(i);
            boolean holds = false;
            for (int k = 0; k < mine.length; k++) {
                String st = mine[k].getStatus();
                boolean counts = !st.equals(Investment.CANCELLED) && !st.equals(Investment.REFUNDED);
                if (counts && mine[k].getCampaignId().equals(u.getCampaignId())) holds = true;
            }
            if (holds) {
                all[n] = u;
                n++;
            }
        }
        Update[] exact = new Update[n];
        for (int i = 0; i < n; i++) exact[i] = all[i];
        return exact;
    }

    /**
     * The Copilot's fact sheet: every listed campaign and tradeable company with Java-calculated
     * numbers, plus this investor's cash, limit and holdings.
     */
    private String copilotFacts(Investor inv) {
        String u = inv.getUsername();
        String text = "Today is " + PlatformClock.todayText() + ".\nCAMPAIGNS OPEN FOR INVESTMENT:\n";
        Campaign[] listed = campaigns.searchListed("", "");
        if (listed.length == 0) text += "(none)\n";
        for (int i = 0; i < listed.length; i++) {
            Campaign c = listed[i];
            String risk = AIFeatures.getCachedRisk(c);
            text += "[" + c.getId() + "] " + c.getCompany() + " | " + c.getSector() + " | stage " + c.getStage()
                    + " | " + c.describeTerms() + " | minimum investment " + Util.money(c.getMinInvestment())
                    + " | raised " + Util.money(c.getRaised()) + String.format(" (%.0f%% of the %s minimum target)", c.getPercentOfMinimum(), Util.money(c.getMinTarget()))
                    + " | maximum " + Util.money(c.getMaximum()) + (c.isFull() ? " (FULL)" : "")
                    + " | " + c.getDaysLeft(PlatformClock.today()) + " days left | valuation multiple " + c.getValuationMultipleText()
                    + " | " + c.getInvestorCount() + " investors | AI risk rating: " + (risk.isEmpty() ? "not analysed yet" : risk)
                    + " | tagline: " + c.getTagline() + "\n";
        }
        text += "FUNDED EQUITY COMPANIES ON THE SECONDARY MARKET:\n";
        int traded = 0;
        for (int i = 0; i < campaigns.getCampaignCount(); i++) {
            Campaign c = campaigns.getCampaign(i);
            if (!(c instanceof EquityCampaign) || !c.getStatus().equals(Campaign.FUNDED)) continue;
            EquityCampaign eq = (EquityCampaign) c;
            Listing[] open = market.getOpenListings(c.getId());
            int forSale = 0;
            for (int k = 0; k < open.length; k++) forSale += open[k].getRemaining();
            text += "[" + c.getId() + "] " + c.getCompany() + " | campaign price " + Util.money(eq.getPricePerShare())
                    + " | last trade price " + Util.money(market.getLastPrice(eq))
                    + " | " + (market.isTradeable(c) ? forSale + " shares for sale" : "locked until " + market.getUnlockDate(c)) + "\n";
            traded++;
        }
        if (traded == 0) text += "(none)\n";

        Portfolio pf = new Portfolio(u, campaigns, investments, market);
        text += "THIS INVESTOR: " + inv.getTypeLabel() + " | available cash " + Util.money(wallets.getAvailable(u));
        if (inv instanceof RetailInvestor) {
            text += " | retail limit left this year " + Util.money(Math.max(0, inv.getYearlyLimit() - investments.investedLast12Months(u)));
        }
        text += " | portfolio value " + Util.money(pf.getCurrentValue()) + " | net gain " + Util.money(pf.getNetGain()) + "\nHOLDINGS:\n";
        for (int i = 0; i < pf.getCount(); i++) {
            HoldingStats h = pf.getHolding(i);
            text += "[" + h.campaign.getId() + "] " + h.campaign.getCompany() + " | " + h.campaign.getType() + " | " + h.investment.getStatus()
                    + " | put in " + Util.money(h.cost) + " | value now " + Util.money(h.currentValue) + " | gain " + Util.money(h.gain)
                    + (h.campaign instanceof EquityCampaign ? String.format(" | owns %.4f%% of the company", h.ownershipPercent) : "") + "\n";
        }
        if (pf.getCount() == 0) text += "(no holdings yet)\n";
        return text;
    }

    /** The founder's other public campaigns and how they ended. */
    private String trackRecordJson(Campaign c) {
        Campaign[] past = campaigns.getTrackRecord(c.getFounderUsername(), c.getId());
        String[] items = new String[past.length];
        for (int i = 0; i < past.length; i++) {
            items[i] = new Json().add("id", past[i].getId()).add("company", past[i].getCompany())
                    .add("status", past[i].getStatus()).add("raised", past[i].getRaised())
                    .add("minTarget", past[i].getMinTarget()).add("year", past[i].getLaunchDate().isEmpty() ? "" : past[i].getLaunchDate().substring(0, 4))
                    .toString();
        }
        return Json.array(items);
    }

    /** Secondary market for one equity campaign: open listings, price history, what this user can sell. */
    private String marketJson(EquityCampaign c, User me) {
        Listing[] open = market.getOpenListings(c.getId());
        String[] ls = new String[open.length];
        for (int i = 0; i < open.length; i++) ls[i] = listingJson(open[i], me.getUsername());
        Trade[] history = market.getTrades(c.getId());
        String[] tr = new String[history.length];
        for (int i = 0; i < history.length; i++) {
            tr[i] = new Json().add("date", history[i].getDate()).add("price", history[i].getPricePerShare())
                    .add("shares", history[i].getShares()).toString();
        }
        Json j = new Json().add("tradeable", market.isTradeable(c)).add("unlockDate", market.getUnlockDate(c))
                .add("campaignPrice", c.getPricePerShare()).add("lastPrice", market.getLastPrice(c))
                .add("minPrice", c.getPricePerShare() * MarketManager.MIN_PRICE_RATE)
                .add("maxPrice", c.getPricePerShare() * MarketManager.MAX_PRICE_RATE)
                .addRaw("listings", Json.array(ls)).addRaw("trades", Json.array(tr));
        if (me instanceof Investor) {
            int owned = (int) market.sharesOwned(me.getUsername(), c.getId());
            j.add("myShares", owned).add("myListed", market.sharesListed(me.getUsername(), c.getId()));
        }
        if (c.getStatus().equals(Campaign.EXITED)) {
            j.add("exitPrice", c.exitPricePerShare(c.getExitValuation()));
        }
        return j.toString();
    }

    private boolean alreadyReported(String username, String campaignId) {
        CampaignReport[] list = campaigns.getReportsFor(campaignId);
        for (int i = 0; i < list.length; i++) {
            if (list[i].getInvestorUsername().equalsIgnoreCase(username)) return true;
        }
        return false;
    }

    private double investmentsTotalIn(String username, String campaignId) {
        Investment[] list = investments.getForCampaign(campaignId);
        double total = 0;
        for (int i = 0; i < list.length; i++) {
            if (list[i].getInvestorUsername().equalsIgnoreCase(username)) total += list[i].getAmount();
        }
        return total;
    }

    // =====================================================================
    //  Admin pages
    // =====================================================================

    private String adminData(Admin a) {
        String[] all = new String[campaigns.getCampaignCount()];
        for (int i = 0; i < all.length; i++) all[i] = cardJson(campaigns.getCampaign(i), true);

        String[] people = new String[users.getUserCount()];
        for (int i = 0; i < people.length; i++) people[i] = userJson(users.getUser(i));

        String[] reps = new String[campaigns.getReportCount()];
        for (int i = 0; i < reps.length; i++) {
            CampaignReport r = campaigns.getReport(i);
            Campaign c = campaigns.find(r.getCampaignId());
            reps[i] = new Json().add("campaignId", r.getCampaignId())
                    .add("company", c == null ? "" : c.getCompany())
                    .add("campaignStatus", c == null ? "" : c.getStatus())
                    .add("reporter", r.getInvestorUsername()).add("date", r.getDate()).add("reason", r.getReason())
                    .add("invested", r.isReporterInvested()).toString();
        }
        return new Json().add("ok", true).add("today", PlatformClock.todayText())
                .addRaw("campaigns", Json.array(all)).addRaw("users", Json.array(people))
                .addRaw("reports", Json.array(reps)).toString();
    }

    private String reviewData(Admin a, String id) throws CampaignStateException {
        Campaign c = campaigns.findOrThrow(id);
        Rejection[] past = campaigns.getRejectionsFor(c.getRegNo());
        String[] rej = new String[past.length];
        for (int i = 0; i < past.length; i++) {
            rej[i] = new Json().add("campaignId", past[i].getCampaignId()).add("date", past[i].getDate())
                    .add("reason", past[i].getReason()).add("reviewer", past[i].getReviewer()).toString();
        }
        return new Json().add("ok", true).addRaw("campaign", detailJson(c, true))
                .addRaw("flags", Json.stringArray(ListingValidator.getFlags(c)))
                .addRaw("pastRejections", Json.array(rej))
                .add("recentRejections", campaigns.countRecentRejections(c.getRegNo()))
                .addRaw("capTable", capTableJson(reports.capTableRows(c))).toString();
    }

    private boolean[] readTicks(Params p) {
        boolean[] ticks = new boolean[Campaign.CHECKLIST_SIZE];
        for (int i = 0; i < ticks.length; i++) ticks[i] = p.isTicked("check" + i);
        return ticks;
    }

    // =====================================================================
    //  AI features (the slow API call happens outside the lock)
    // =====================================================================

    private boolean isAICall(String name) {
        return name.equals("pitchCoach") || name.equals("reviewAssistant") || name.equals("dueDiligence")
                || name.equals("explainDeal") || name.equals("askAI") || name.equals("draftUpdate") || name.equals("copilot");
    }

    private String handleAI(String name, Params p, String token) throws AIServiceException, AuthenticationException,
            CampaignStateException, InvalidInputException, InvestmentLimitException {
        if (name.equals("copilot")) {
            User u;
            String facts;
            synchronized (lock) {
                u = currentUser(token);
                facts = copilotFacts(investor(u));
            }
            AIResult r = AIFeatures.copilot(u.getUsername(), p.get("question"), facts);
            return new Json().add("ok", true).add("raw", r.getRaw()).add("disclaimer", LegalTexts.AI_DISCLAIMER).toString();
        }
        if (name.equals("draftUpdate")) {
            User u;
            Campaign owned;
            synchronized (lock) {
                u = currentUser(token);
                owned = campaigns.findOwned(founder(u).getUsername(), p.get("id"));
            }
            String[] draft = AIFeatures.draftUpdate(u.getUsername(), owned, p.get("notes"));
            return new Json().add("ok", true).add("title", draft[0]).add("body", draft[1])
                    .add("disclaimer", LegalTexts.AI_DISCLAIMER).toString();
        }
        User me;
        Campaign c;
        String numbers = "";
        synchronized (lock) {
            me = currentUser(token);
            c = campaigns.findOrThrow(p.get("id"));
            if (name.equals("pitchCoach")) campaigns.findOwned(founder(me).getUsername(), c.getId());
            if (name.equals("reviewAssistant")) admin(me);
            if (name.equals("explainDeal")) {
                numbers = investments.quote(investor(me).getUsername(), c.getId(), p.get("amount"));
                if (c instanceof SAFECampaign) {
                    double cost = c.calculateCost(Util.round2(Util.parseAmount(p.get("amount"), "Amount")));
                    numbers += "\n" + ((SAFECampaign) c).describeScenarios(cost);
                }
            }
            if (name.equals("askAI")) {
                investor(me);
                String amount = AIFeatures.findAmount(p.get("question"));
                if (!amount.isEmpty() && c.isAcceptingMoney()) {
                    try {
                        numbers = investments.quote(me.getUsername(), c.getId(), amount);
                    } catch (InvestmentLimitException e) {
                        numbers = "For $" + amount + ": " + e.getMessage();
                    } catch (InvalidInputException e) {
                        numbers = "For $" + amount + ": " + e.getMessage();
                    }
                }
            }
        }

        AIResult r;
        if (name.equals("pitchCoach")) r = AIFeatures.pitchCoach(me.getUsername(), c);
        else if (name.equals("reviewAssistant")) r = AIFeatures.reviewAssistant(me.getUsername(), c);
        else if (name.equals("dueDiligence")) r = AIFeatures.dueDiligence(me.getUsername(), c);
        else if (name.equals("explainDeal")) r = AIFeatures.explainDeal(me.getUsername(), c, numbers);
        else r = AIFeatures.askAI(me.getUsername(), c, p.get("question"), numbers);

        String[] sections = new String[r.getSectionCount()];
        for (int i = 0; i < sections.length; i++) {
            sections[i] = new Json().add("name", r.getSectionName(i))
                    .addRaw("items", Json.stringArray(r.getSectionItems(i))).toString();
        }
        return new Json().add("ok", true).add("badge", r.getBadge()).add("formatted", r.isFormatted())
                .addRaw("sections", Json.array(sections)).add("raw", r.getRaw())
                .add("disclaimer", LegalTexts.AI_DISCLAIMER).toString();
    }

    // =====================================================================
    //  JSON views of the model
    // =====================================================================

    private String userJson(User u) {
        Json j = new Json().add("username", u.getUsername()).add("fullName", u.getFullName())
                .add("role", u.getRole()).add("active", u.isActive()).add("verification", u.getVerificationLevel());
        if (u instanceof Investor) {
            Investor inv = (Investor) u;
            j.add("investorType", inv.getTypeLabel()).add("income", inv.getAnnualIncome());
        }
        return j.toString();
    }

    /** What a campaign card needs. Investor names are never included. */
    private String cardJson(Campaign c, boolean privateView) {
        User founder = users.find(c.getFounderUsername());
        Json j = new Json().add("id", c.getId()).add("company", c.getCompany()).add("tagline", c.getTagline())
                .add("sector", c.getSector()).add("stage", c.getStage()).add("type", c.getType())
                .add("status", c.getStatus()).add("terms", c.describeTerms())
                .add("minTarget", c.getMinTarget()).add("maximum", c.getMaximum()).add("raised", c.getRaised())
                .add("percentOfMin", c.getPercentOfMinimum())
                .add("percentOfMax", c.getMaximum() > 0 ? c.getRaised() / c.getMaximum() * 100 : 0)
                .add("investors", c.getInvestorCount()).add("daysLeft", c.getDaysLeft(PlatformClock.today()))
                .add("deadline", c.getDeadline()).add("minInvestment", c.getMinInvestment())
                .add("verification", founder == null ? "NONE" : founder.getVerificationLevel())
                .add("risk", AIFeatures.getCachedRisk(c)).add("noticeEnd", c.getNoticeEndDate())
                .add("full", c.getStatus().equals(Campaign.LIVE) && c.isFull())
                .add("fundedDate", c.getFundedDate()).add("exitValuation", c.getExitValuation()).add("exitDate", c.getExitDate());
        if (privateView) {
            j.add("founder", c.getFounderUsername()).add("rejectReason", c.getRejectReason())
             .add("reportCount", c.getReportCount()).add("adminNote", c.getAdminNote())
             .add("approvedDate", c.getApprovedDate()).add("launchDate", c.getLaunchDate())
             .add("platformFee", c.getPlatformFee());
        }
        return j.toString();
    }

    /** The whole application (everything in it is public once LIVE) plus funding state. */
    private String detailJson(Campaign c, boolean privateView) {
        String[] founders = new String[c.getFounderCount()];
        for (int i = 0; i < founders.length; i++) {
            founders[i] = new Json().add("name", c.getFounderName(i)).add("role", c.getFounderRole(i))
                    .add("link", c.getFounderLink(i)).toString();
        }
        String[] owners = new String[c.getOwnerCount()];
        for (int i = 0; i < owners.length; i++) {
            owners[i] = new Json().add("name", c.getOwnerName(i)).add("percent", c.getOwnerPercent(i)).toString();
        }
        String[] funds = new String[c.getFundCount()];
        for (int i = 0; i < funds.length; i++) {
            funds[i] = new Json().add("item", c.getFundItem(i)).add("amount", c.getFundAmount(i)).toString();
        }
        String[] checklist = new String[Campaign.CHECKLIST_SIZE];
        for (int i = 0; i < checklist.length; i++) checklist[i] = c.getChecklistItem(i) ? "true" : "false";

        Json j = new Json().addRaw("card", cardJson(c, privateView))
                .add("regNo", c.getRegNo()).add("country", c.getCountry()).add("regDate", c.getRegDate())
                .add("website", c.getWebsite()).add("problem", c.getProblem()).add("productLink", c.getProductLink())
                .add("customers", c.getCustomers())
                .addRaw("revenue", "[" + Json.number(c.getRevenue(0)) + "," + Json.number(c.getRevenue(1)) + ","
                        + Json.number(c.getRevenue(2)) + "]")
                .add("averageRevenue", c.getAverageRevenue()).add("revenueGrowth", c.getRevenueGrowth())
                .add("evidenceLink", c.getEvidenceLink())
                .addRaw("founders", Json.array(founders)).add("pastIssues", c.hasPastIssues())
                .add("pastIssuesNote", c.getPastIssuesNote())
                .add("raisedBefore", c.getRaisedBefore()).add("debts", c.getDebts())
                .addRaw("owners", Json.array(owners)).addRaw("funds", Json.array(funds))
                .add("term1", c.getTerm1()).add("term2", c.getTerm2())
                .add("durationDays", c.getDurationDays())
                .addRaw("risks", Json.stringArray(new String[]{c.getRisk(0), c.getRisk(1), c.getRisk(2)}))
                .add("valuationMultiple", c.getValuationMultipleText());
        if (c instanceof EquityCampaign) j.add("pricePerShare", ((EquityCampaign) c).getPricePerShare());
        if (privateView) {
            j.add("declarationAccepted", c.isDeclarationAccepted()).add("reviewer", c.getReviewer())
             .addRaw("checklist", Json.array(checklist)).add("submittedDate", c.getSubmittedDate());
        }
        return j.toString();
    }

    /** Fixed texts and lists the pages need (legal texts, sectors, checklist, report reasons). */
    private String legal() {
        return new Json().add("ok", true)
                .add("platformTerms", LegalTexts.PLATFORM_TERMS)
                .addRaw("founderDeclaration", Json.stringArray(LegalTexts.FOUNDER_DECLARATION))
                .add("riskAcknowledgement", LegalTexts.RISK_ACKNOWLEDGEMENT)
                .add("aiDisclaimer", LegalTexts.AI_DISCLAIMER)
                .addRaw("checklist", Json.stringArray(LegalTexts.CHECKLIST))
                .addRaw("sectors", Json.stringArray(Campaign.SECTORS))
                .addRaw("reportReasons", Json.stringArray(CampaignReport.REASONS))
                .addRaw("stepNames", Json.stringArray(ListingValidator.STEP_NAMES))
                .add("today", PlatformClock.todayText()).toString();
    }
}
