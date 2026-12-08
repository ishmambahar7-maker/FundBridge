import java.time.LocalDate;
import java.time.LocalTime;

/**
 * The simulated "today" for the demo. The admin advances it to reach campaign
 * deadlines without waiting real days. Saved in system.txt as today=YYYY-MM-DD.
 */
public class PlatformClock {
    private static LocalDate today = LocalDate.now();

    public static LocalDate today() {
        return today;
    }

    public static String todayText() {
        return today.toString();
    }

    public static void setToday(LocalDate date) {
        today = date;
    }

    public static void advanceDays(int days) throws InvalidInputException {
        if (days < 1 || days > 365) {
            throw new InvalidInputException("Days to advance must be between 1 and 365.");
        }
        today = today.plusDays(days);
    }

    /** Simulated date plus the real clock time, e.g. 2026-12-07 14:32 (used in logs and agreements). */
    public static String timestamp() {
        LocalTime now = LocalTime.now();
        return today + " " + String.format("%02d:%02d", now.getHour(), now.getMinute());
    }
}
