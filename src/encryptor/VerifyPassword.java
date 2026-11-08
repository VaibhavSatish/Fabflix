package encryptor;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import org.jasypt.util.password.StrongPasswordEncryptor;

public class VerifyPassword {

	/*
	 * After you update the passwords in customers table, you can use this program as an example to verify the password.
	 *   
	 * Verification is accomplished by the following line:
	 * new StrongPasswordEncryptor().checkPassword(password, encryptedPassword);
	 * 
	 * Note that you need to use the same StrongPasswordEncryptor when encrypting the passwords.
	 */
	public static void main(String[] args) throws Exception {

		System.out.println(verifyCredentials("a@email.com", "a2"));
		System.out.println(verifyCredentials("a@email.com", "a3"));

	}

	private static boolean verifyCredentials(String email, String password) throws Exception {
		String loginUser = System.getenv("FABFLIX_DB_USER");
		String loginPasswd = System.getenv("FABFLIX_DB_PASSWORD");
		String loginUrl = "jdbc:mysql://localhost:3306/moviedb";
		Class.forName("com.mysql.cj.jdbc.Driver");
		try(Connection connection = DriverManager.getConnection(loginUrl, loginUser, loginPasswd);
		    Statement statement = connection.createStatement();
            ResultSet rs = statement.executeQuery(String.format("SELECT * from customers where email='%s'", email))) {
            if (!rs.next()) return false;
            // Gets the encrypted password from the database.
            String encryptedPassword = rs.getString("password");
            // Compares the user input password with encrypted password stored in the database.
            return new StrongPasswordEncryptor().checkPassword(password, encryptedPassword);
        }
	}

}
