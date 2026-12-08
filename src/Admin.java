/** Reviews listing applications and runs the platform (advance date, pause, remove, suspend). */
public class Admin extends User {

    public Admin(String username, String password, String fullName) {
        super(username, password, fullName);
    }

    @Override
    public String getRole() {
        return "ADMIN";
    }
}
