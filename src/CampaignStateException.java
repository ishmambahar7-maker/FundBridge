/** Thrown when: The action is not allowed for the campaign's current status (e.g. editing a LIVE campaign). */
public class CampaignStateException extends Exception {
    public CampaignStateException(String message) {
        super(message);
    }
}
