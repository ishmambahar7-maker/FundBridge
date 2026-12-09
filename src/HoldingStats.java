/**
 * The numbers for one holding in the analytical wallet, worked out by Portfolio.
 * Which fields matter depends on the deal type; the others stay 0.
 */
public class HoldingStats {
    // ----- every holding -----
    public Investment investment;
    public Campaign campaign;
    public double cost;            // money still invested in this holding (what was paid for it)
    public double cashReturned;    // repayments or exit payout received
    public double currentValue;    // what it is worth now (see Portfolio for how each type is valued)
    public double gain;            // cashReturned + currentValue - cost
    public double gainPercent;

    // ----- equity -----
    public double shares;
    public double ownershipPercent;   // % of the whole company
    public double pricePaid;          // per share
    public double currentPrice;       // per share: last trade, exit price, or campaign price

    // ----- SAFE -----
    public double safeCap;
    public double ownershipAtCap;     // % of the company if it converts at the cap

    // ----- revenue share -----
    public double repaymentCap;       // most this holding will ever be repaid
    public double stillOwed;
    public double repaidPercent;
    public double revenuePoolPercent; // % of the company's monthly revenue paid to this holding
    public double estimatedMonthly;   // at the founder's recent average revenue
}
