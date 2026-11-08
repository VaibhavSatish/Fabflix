package etl;

public class Helpers {
    public static String getURL() {
        String url = System.getenv("FABFLIX_DB_URL");
        if (url == null || url.trim().isEmpty()) {
            return "jdbc:mysql://localhost:3306/moviedb";
        }
        return url;
    }

    public static String getUser() {
        String user = System.getenv("FABFLIX_DB_USER");
        return (user != null && !user.trim().isEmpty()) ? user : "mytestuser";
    }

    public static String getPassword() {
        String password = System.getenv("FABFLIX_DB_PASSWORD");
        return (password != null && !password.trim().isEmpty()) ? password : "My6$Password";
    }


    public static boolean isNumeric(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        for (char c : s.toCharArray()) {

            // Check if the character is not a decimal
            // (between 0-9 in ASCII range)
            if (!(c >= '0' && c <= '9')) {

                // Return false if any non-decimal character is found
                return false;
            }
        }
        return true;
    }

    public static String formatName(String name) {
        /* Removes any special characters(~, \', etc) and formats nickName to
        *   this format ('nickName')
        */
        if (name == null || name.trim().isEmpty()) {
            return "";
        }

        // Replace ~ with space
        name = name.replace('~', ' ');

        // Add a space between two capital letters in same word
        name = name.replaceAll("(?<=[a-z])(?=[A-Z])", " ");

        // Add a space before common prefix
        name = name.replaceAll("(?<=[a-zA-Z])(?=\\b(jr|sr|i{1,3}|iv|v|vi{0,3}|ix|x)\\.?)", " ");

        // Add period after prefix and roman numerals
        name = name.replaceAll("(?<=[a-zA-Z])(?=\\b(jr|sr)\\.?)", " ")
                .replaceAll("(?<=[a-z])(?=\\b(I{1,3}|IV|V|VI{0,3}|IX|X)\\b)", " ");

        // Standardize casing and period for prefix by adding space and dot
        name = name.replaceAll("(?i)\\bjr\\.?\\.?", " Jr.")
                .replaceAll("(?i)\\bsr\\.?\\.?", " Sr.");

        // Replace ` in nickname with '
        name = name.replace('`','\'' );

        // Remove TeX accent escapes like \', \", \`, \^, \~, or bare \
        name = name.replaceAll("\\\\([\"'`^~=])?", "").replace("\\", "");

        // Collapse multiple spaces and trim
        return name.replaceAll("\\s+", " ").trim();
    }
}
