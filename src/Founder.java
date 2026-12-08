/** A user who creates campaigns to raise money for their company. */
public class Founder extends User {

    public Founder(String username, String password, String fullName) {
        super(username, password, fullName);
    }

    @Override
    public String getRole() {
        return "FOUNDER";
    }
}
