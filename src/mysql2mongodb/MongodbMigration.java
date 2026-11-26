package mysql2mongodb;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoDatabase;

import java.sql.Connection;

public class MongodbMigration {

    public static void main(String[] args) {
        try {
            new MongodbMigration().run();
        } catch (Exception e) {
            System.err.println("Migration failed: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }

    public void run() throws Exception {
        long start = System.currentTimeMillis();

        System.out.println("=== Fabflix MongoDB Migration ===");
        System.out.printf("  MySQL:   %s%n", MigrationUtils.MYSQL_URL);
        System.out.printf("  MongoDB: %s / %s%n%n", MigrationUtils.MONGO_URI, MigrationUtils.MONGO_DB);

        try (Connection mysql = MigrationUtils.getMysqlConnection();
             MongoClient client = MongoClients.create(MigrationUtils.MONGO_URI)) {

            MongoDatabase db = client.getDatabase(MigrationUtils.MONGO_DB);


            System.out.println("[1/5] movies");
            int movies = MigrateMovies.migrateMovies(mysql, db);
            MigrateMovies.createMovieIndex(db.getCollection(MigrateMovies.COLLECTION_NAME));
            System.out.printf("  %d documents inserted.%n%n", movies);

            System.out.println("[2/5] users");
            int users = MigrateUsers.migrateUsers(mysql, db);
            MigrateUsers.createUserIndex(db.getCollection(MigrateUsers.COLLECTION_NAME));
            System.out.printf("  %d documents inserted.%n%n", users);

            System.out.println("[3/5] unlinked credit cards");
            int credit_cards = MigrateCreditCards.migrateCreditCards(mysql, db);
            MigrateCreditCards.createCreditCardIndex(
                    db.getCollection(MigrateCreditCards.COLLECTION_NAME)
            );
            System.out.printf("  %d documents inserted.%n%n", credit_cards);

            System.out.println("[4/5] employees");
            int employees = MigrateEmployees.migrateEmployees(mysql, db);
            MigrateEmployees.createEmployeeIndex(db.getCollection(MigrateEmployees.COLLECTION_NAME));
            System.out.printf(" %d documents inserted.%n%n", employees);

            System.out.println("[5/5] stars");
            int stars = MigrateStars.migrateStars(mysql, db);
            MigrateStars.createStarIndex(db.getCollection(MigrateStars.COLLECTION_NAME));
            System.out.printf("  %d documents inserted.%n%n", stars);
        }

        System.out.printf("Migration complete in %d ms.%n", System.currentTimeMillis() - start);
    }
}