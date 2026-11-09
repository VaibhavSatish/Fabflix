package encryptor;

import org.jasypt.util.password.PasswordEncryptor;
import org.jasypt.util.password.StrongPasswordEncryptor;

import java.sql.*;
import java.util.ArrayList;

public class UpdateSecurePassword {

    /*
     * This program encrypts every password in the Customers table in the moviedb database.
     *
     * You should only run this program **once**, because this program encrypts and replaces the existing password
     *  replace them. If you run it more again it will encrypt the already encrypted password then replace it.
     */
    public static void run(String table, String idRow, String passwordRow) throws Exception {
        String loginUser = System.getenv("FABFLIX_DB_USER");
        String loginPasswd = System.getenv("FABFLIX_DB_PASSWORD");
        String loginUrl = "jdbc:mysql://localhost:3306/moviedb";
        Class.forName("com.mysql.cj.jdbc.Driver");
        try (Connection connection = DriverManager.getConnection(loginUrl, loginUser, loginPasswd)) {
            // Changes the customers table password column from VARCHAR(20) to VARCHAR(128)
            String alterQuery = String.format("ALTER TABLE %s MODIFY COLUMN password VARCHAR(128)", table);
            PreparedStatement statement = connection.prepareStatement(alterQuery);
            int alterResult = statement.executeUpdate();
            System.out.println(String.format("Altering %s table schema completed. ", table) + alterResult + " rows affected.");
            ArrayList<PreparedStatement> updateQueryList = new ArrayList<>();
            String executeQuery = String.format("SELECT %s, %s FROM %s", idRow, passwordRow, table);
            PreparedStatement executeStatement = connection.prepareStatement(executeQuery);


            try (ResultSet resultSet = executeStatement.executeQuery()) {

                // We use the StrongPasswordEncryptor from jasypt library (Java Simplified Encryption).
                // It uses SHA-256 algorithm and 10,000 iterations to calculate the encrypted password.
                PasswordEncryptor passwordEncryptor = new StrongPasswordEncryptor();
                System.out.println("Encrypting passwords. This might take a while.");
                while (resultSet.next()) {
                    // Gets the ID and plain text password from current table
                    String id = resultSet.getString(idRow);
                    String password = resultSet.getString(passwordRow);
                    // Encrypts the password and adds a update query to the list
                    String encryptedPassword = passwordEncryptor.encryptPassword(password);
                    String updateQuery =
                            String.format("UPDATE %s SET %s = ? WHERE %s = ?;", table, passwordRow, idRow);
                    PreparedStatement updateStatement = connection.prepareStatement(updateQuery);
                    updateStatement.setString(1, encryptedPassword);
                    updateStatement.setString(2, id);
                    updateQueryList.add(updateStatement);
                }
            }

            // Executes the update queries to update the password
            System.out.println("Overwriting plain text passwords with encrypted ones.");
            int affectedRowsCount = 0;
            for (PreparedStatement updateQuery : updateQueryList) {
                int updateResult = updateQuery.executeUpdate();
                affectedRowsCount += updateResult;
            }
            System.out.println("Updating password completed. " + affectedRowsCount + " rows affected.");
            System.out.println("Complete.");
        }
    }
    public static void main(String[] args) throws Exception {
        UpdateSecurePassword.run("EMPLOYEES", "fullname", "password");
        UpdateSecurePassword.run("CUSTOMERS", "id", "password");
    }
}
