/**
 * Every investor's wallet and the full history of money movements.
 * Wallet[] and Transaction[], each with its own counter.
 */
public class WalletManager {
    public static final double MAX_DEPOSIT = 100000;

    private Wallet[] wallets = new Wallet[50];
    private int walletCount = 0;

    private Transaction[] transactions = new Transaction[200];
    private int transactionCount = 0;
    private int nextTransactionNumber = 1;

    /** Finds the user's wallet, creating an empty one the first time. */
    public Wallet getWallet(String username) {
        for (int i = 0; i < walletCount; i++) {
            if (wallets[i].getUsername().equalsIgnoreCase(username)) return wallets[i];
        }
        Wallet w = new Wallet(username, 0);
        addWallet(w);
        return w;
    }

    public double getAvailable(String username) {
        return getWallet(username).getAvailable();
    }

    /** "Add demo funds" button: FundBridge is a simulation, so no real money moves. */
    public void deposit(String username, String amountText) throws InvalidInputException {
        double amount = Util.round2(Util.parseAmount(amountText, "Deposit amount"));
        if (amount <= 0 || amount > MAX_DEPOSIT) {
            throw new InvalidInputException("Deposit must be more than $0 and at most " + Util.money(MAX_DEPOSIT) + ".");
        }
        getWallet(username).add(amount);
        record(username, Transaction.DEPOSIT, amount, "-", "Demo funds added");
    }

    /** Moves money out of Available (into escrow). Throws if the balance is too small. */
    public void take(String username, double amount, String type, String campaignId, String note)
            throws InsufficientFundsException {
        Wallet w = getWallet(username);
        if (amount > w.getAvailable() + 0.001) {
            throw new InsufficientFundsException("Not enough money in your wallet. Available: "
                    + Util.money(w.getAvailable()) + ", needed: " + Util.money(amount) + ".");
        }
        w.take(amount);
        record(username, type, amount, campaignId, note);
    }

    /** Puts money back into Available (cancel, refund or revenue share payout). */
    public void give(String username, double amount, String type, String campaignId, String note) {
        getWallet(username).add(amount);
        record(username, type, amount, campaignId, note);
    }

    /** Adds a history line. ISSUE uses this directly because no balance changes. */
    public void record(String username, String type, double amount, String campaignId, String note) {
        String id = "T" + String.format("%03d", nextTransactionNumber);
        nextTransactionNumber++;
        note = Util.clean(note);
        if (note.isEmpty()) note = "-";   // never save an empty last field
        addTransaction(new Transaction(id, username, PlatformClock.todayText(), type,
                Util.round2(amount), campaignId, note));
    }

    /** One user's history, newest first, in an array of exactly the right size. */
    public Transaction[] getHistory(String username) {
        int n = 0;
        for (int i = 0; i < transactionCount; i++) {
            if (transactions[i].getUsername().equalsIgnoreCase(username)) n++;
        }
        Transaction[] result = new Transaction[n];
        int k = 0;
        for (int i = transactionCount - 1; i >= 0; i--) {
            if (transactions[i].getUsername().equalsIgnoreCase(username)) {
                result[k] = transactions[i];
                k++;
            }
        }
        return result;
    }

    /** Total demo money ever deposited by a user (used to check the wallet balance rule). */
    public double getTotalDeposited(String username) {
        double total = 0;
        for (int i = 0; i < transactionCount; i++) {
            Transaction t = transactions[i];
            if (t.getUsername().equalsIgnoreCase(username) && t.getType().equals(Transaction.DEPOSIT)) {
                total += t.getAmount();
            }
        }
        return Util.round2(total);
    }

    // ================= Used by FileManager =================

    public void addWallet(Wallet w) {
        if (walletCount == wallets.length) {
            Wallet[] bigger = new Wallet[wallets.length * 2];
            for (int i = 0; i < walletCount; i++) bigger[i] = wallets[i];
            wallets = bigger;
        }
        wallets[walletCount] = w;
        walletCount++;
    }

    /** Adds a loaded transaction and keeps the next id above every id seen. */
    public void addTransaction(Transaction t) {
        if (transactionCount == transactions.length) {
            Transaction[] bigger = new Transaction[transactions.length * 2];
            for (int i = 0; i < transactionCount; i++) bigger[i] = transactions[i];
            transactions = bigger;
        }
        transactions[transactionCount] = t;
        transactionCount++;
        try {
            int number = Integer.parseInt(t.getId().substring(1));
            if (number >= nextTransactionNumber) nextTransactionNumber = number + 1;
        } catch (NumberFormatException e) {
            // an id that isn't T + number doesn't affect the counter
        }
    }

    public int getWalletCount() { return walletCount; }
    public Wallet getWalletAt(int i) { return wallets[i]; }
    public int getTransactionCount() { return transactionCount; }
    public Transaction getTransaction(int i) { return transactions[i]; }
}
