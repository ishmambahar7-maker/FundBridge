/**
 * One investor's money. Only the available balance is stored;
 * "held in escrow" and "invested" are calculated from the investor's investments.
 */
public class Wallet {
    private String username;
    private double available;

    public Wallet(String username, double available) {
        this.username = username;
        this.available = available;
    }

    public String getUsername() { return username; }
    public double getAvailable() { return available; }

    public void add(double amount) {
        available = Util.round2(available + amount);
    }

    public void take(double amount) {
        available = Util.round2(available - amount);
    }

    /** username|available */
    public String toFileLine() {
        return username + "|" + Util.money2(available);
    }
}
