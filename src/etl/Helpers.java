package etl;

public class Helpers {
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
}
