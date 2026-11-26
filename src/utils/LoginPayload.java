package utils;

public class LoginPayload {
    public String email;
    public String password;
    public String recaptcha;

    public LoginPayload(String email, String password, String recaptcha) {
        this.email = email;
        this.password = password;
        this.recaptcha = recaptcha;
    }
}
