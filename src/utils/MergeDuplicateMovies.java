package utils;

import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import org.bson.Document;

import java.util.*;

import static com.mongodb.client.model.Filters.*;

/**
 * Scans all movies across ALL years in MongoDB and merges duplicates with the same title.
 */
public class MergeDuplicateMovies {

    public static void main(String[] args) {
        System.out.println("Connecting to MongoDB: " + DatabaseUtils.DB_URL + " / " + DatabaseUtils.DB_NAME);
        try (MongoClient client = MongoClients.create(DatabaseUtils.DB_URL)) {
            MongoDatabase db = client.getDatabase(DatabaseUtils.DB_NAME);
            MongoCollection<Document> moviesColl = db.getCollection("movies");
            MongoCollection<Document> starsColl = db.getCollection("stars");

            long totalMovies = moviesColl.countDocuments();
            System.out.println("Total movies in database before merge: " + totalMovies);

            // Group movies by normalized title
            Map<String, List<Document>> titleMap = new LinkedHashMap<>();
            for (Document doc : moviesColl.find()) {
                String title = doc.getString("title");
                if (title == null || title.trim().isEmpty()) continue;
                String norm = title.trim().toLowerCase();
                titleMap.computeIfAbsent(norm, k -> new ArrayList<>()).add(doc);
            }

            int mergedGroupCount = 0;
            int deletedMovieCount = 0;

            for (Map.Entry<String, List<Document>> entry : titleMap.entrySet()) {
                List<Document> docs = entry.getValue();
                if (docs.size() <= 1) continue;

                // Pick the best authoritative document:
                // 1. Prefers having a non-null rating
                // 2. Prefers year != 2000 (2000 was the parser fallback for missing years)
                // 3. Prefers director != "Unknown" and non-empty
                // 4. Prefers having genres
                Document bestDoc = docs.get(0);
                for (int i = 1; i < docs.size(); i++) {
                    Document cand = docs.get(i);
                    if (scoreDoc(cand) > scoreDoc(bestDoc)) {
                        bestDoc = cand;
                    }
                }

                String bestId = bestDoc.getString("_id");
                String bestTitle = bestDoc.getString("title");
                Integer bestYear = bestDoc.getInteger("year");
                String bestDirector = bestDoc.getString("director");
                Object bestRating = bestDoc.get("rating");

                // Merge stars and genres from all documents in the group
                List<Document> mergedStars = new ArrayList<>();
                Set<String> seenStarKeys = new HashSet<>();

                List<String> mergedGenres = new ArrayList<>();
                Set<String> seenGenres = new HashSet<>();

                // Seed with bestDoc
                addStars(bestDoc, mergedStars, seenStarKeys);
                addGenres(bestDoc, mergedGenres, seenGenres);

                List<String> idsToDelete = new ArrayList<>();

                for (Document other : docs) {
                    String otherId = other.getString("_id");
                    if (otherId.equals(bestId)) continue;

                    idsToDelete.add(otherId);
                    addStars(other, mergedStars, seenStarKeys);
                    addGenres(other, mergedGenres, seenGenres);

                    // If bestDoc had unknown director but other has known director, take it
                    if ((bestDirector == null || "unknown".equalsIgnoreCase(bestDirector.trim()))
                            && other.getString("director") != null
                            && !"unknown".equalsIgnoreCase(other.getString("director").trim())) {
                        bestDirector = other.getString("director");
                    }

                    // If bestDoc had no rating but other does, take it
                    if (bestRating == null && other.get("rating") != null) {
                        bestRating = other.get("rating");
                    }

                    // If bestDoc had year 2000 but other has a specific year, take it
                    if (bestYear != null && bestYear == 2000 && other.getInteger("year") != null && other.getInteger("year") != 2000) {
                        bestYear = other.getInteger("year");
                    }
                }

                System.out.printf("Merging %d copies of '%s' (Winner ID: %s, Year: %s) -> Removing %s%n",
                        docs.size(), bestTitle, bestId, bestYear, idsToDelete);

                // Update best document
                Document updateFields = new Document()
                        .append("stars", mergedStars)
                        .append("genres", mergedGenres);
                if (bestDirector != null) updateFields.append("director", bestDirector);
                if (bestYear != null) updateFields.append("year", bestYear);
                if (bestRating != null) updateFields.append("rating", bestRating);

                moviesColl.updateOne(eq("_id", bestId), new Document("$set", updateFields));

                // Update references in stars collection for each deleted movie ID
                for (String delId : idsToDelete) {
                    for (Document s : starsColl.find(eq("movies.id", delId))) {
                        List<Document> starMovies = s.getList("movies", Document.class);
                        if (starMovies != null) {
                            List<Document> updatedMovies = new ArrayList<>();
                            Set<String> seenMids = new HashSet<>();
                            for (Document sm : starMovies) {
                                String mid = sm.getString("id");
                                if (delId.equals(mid)) {
                                    sm.put("id", bestId);
                                    mid = bestId;
                                }
                                if (!seenMids.contains(mid)) {
                                    seenMids.add(mid);
                                    updatedMovies.add(sm);
                                }
                            }
                            starsColl.updateOne(eq("_id", s.getString("_id")),
                                    new Document("$set", new Document("movies", updatedMovies)));
                        }
                    }

                    // Delete the duplicate movie
                    moviesColl.deleteOne(eq("_id", delId));
                    deletedMovieCount++;
                }

                mergedGroupCount++;
            }

            long totalMoviesAfter = moviesColl.countDocuments();
            System.out.println("Merge complete!");
            System.out.println("Duplicate title groups merged: " + mergedGroupCount);
            System.out.println("Total duplicate documents removed: " + deletedMovieCount);
            System.out.println("Total movies in database after merge: " + totalMoviesAfter);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static int scoreDoc(Document doc) {
        int score = 0;
        if (doc.get("rating") != null) score += 100;
        Integer yr = doc.getInteger("year");
        if (yr != null && yr > 0) {
            if (yr != 2000) score += 50; // Real parsed year
            else score += 10;
        }
        String dir = doc.getString("director");
        if (dir != null && !dir.trim().isEmpty() && !"unknown".equalsIgnoreCase(dir.trim())) {
            score += 30;
        }
        List<?> genres = doc.getList("genres", String.class);
        if (genres != null && !genres.isEmpty()) score += 20;
        List<?> stars = doc.getList("stars", Document.class);
        if (stars != null && !stars.isEmpty()) score += 10;
        return score;
    }

    private static void addStars(Document doc, List<Document> mergedStars, Set<String> seenStarKeys) {
        List<Document> stars = doc.getList("stars", Document.class);
        if (stars == null) return;
        for (Document s : stars) {
            if (s == null) continue;
            String sid = s.getString("id");
            String sname = s.getString("name");
            String key = sid != null ? sid : (sname != null ? sname.toLowerCase() : "");
            if (!key.isEmpty() && !seenStarKeys.contains(key)) {
                seenStarKeys.add(key);
                mergedStars.add(s);
            }
        }
    }

    private static void addGenres(Document doc, List<String> mergedGenres, Set<String> seenGenres) {
        List<String> genres = doc.getList("genres", String.class);
        if (genres == null) return;
        for (String g : genres) {
            if (g != null && !g.trim().isEmpty()) {
                String trimmed = g.trim();
                if (!seenGenres.contains(trimmed)) {
                    seenGenres.add(trimmed);
                    mergedGenres.add(trimmed);
                }
            }
        }
    }
}
