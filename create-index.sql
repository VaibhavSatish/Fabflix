-- ============================================================
-- Full Table Indexing for moviedb
-- Optimizes queries across all servlets and stored procedures
-- ============================================================
-- Run this AFTER createtable.sql and seed data have been loaded:
--   mysql -u root -p moviedb < create-index.sql
-- ============================================================

USE moviedb;

-- ============================================================
-- movies table
-- ============================================================

-- servlets.MoviesServlet: WHERE m.title LIKE '?%' (prefix search / browse)
-- Also benefits ORDER BY m.title and stored-procedure duplicate check
CREATE INDEX idx_movies_title ON movies (title);

-- servlets.MoviesServlet: WHERE m.year = ?
-- Also benefits ORDER BY m.year (servlets.SingleStarServlet GROUP_CONCAT ordering)
CREATE INDEX idx_movies_year ON movies (year);

-- servlets.MoviesServlet: WHERE m.director LIKE '%?%'
-- Full-text index to accelerate substring searches on director
CREATE FULLTEXT INDEX idx_movies_director_ft ON movies (director);

-- Stored procedure: WHERE title = ? AND year = ? AND director = ?
-- Composite index for exact-match duplicate detection in add_movie
CREATE INDEX idx_movies_title_year_director ON movies (title, year, director);


-- ============================================================
-- stars table
-- ============================================================

-- servlets.MoviesServlet: WHERE s.name LIKE '%?%' (star name search)
-- Stored procedure: WHERE name = ? (star lookup)
-- Also benefits ORDER BY s.name in star-ranking subqueries
CREATE INDEX idx_stars_name ON stars (name);


-- ============================================================
-- stars_in_movies table
-- ============================================================
-- PK is (star_id, movie_id) — covers lookups by star_id first.
--
-- servlets.MoviesServlet / servlets.SingleMovieServlet: JOIN ON sim.movie_id = m.id
-- This is the most critical missing index — every movie listing
-- query joins on movie_id, but the composite PK starts with star_id
-- so MySQL cannot use it for movie_id lookups.
CREATE INDEX idx_sim_movie_id ON stars_in_movies (movie_id);

-- Star-ranking subquery: SELECT COUNT(*) FROM stars_in_movies WHERE star_id = ?
-- Already covered by the PK (star_id, movie_id) — no extra index needed.


-- ============================================================
-- genres_in_movies table
-- ============================================================
-- PK is (genre_id, movie_id) — covers lookups by genre_id first.
--
-- servlets.MoviesServlet / servlets.SingleMovieServlet: JOIN ON gim.movie_id = m.id
-- Same pattern as stars_in_movies — the reverse-direction join on
-- movie_id is not covered by the composite PK.
CREATE INDEX idx_gim_movie_id ON genres_in_movies (movie_id);


-- ============================================================
-- genres table
-- ============================================================

-- servlets.GenresServlet: ORDER BY name ASC
-- servlets.MoviesServlet: WHERE g.name = ? (genre browse)
-- Stored procedure: WHERE name = ? (genre lookup)
CREATE INDEX idx_genres_name ON genres (name);


-- ============================================================
-- ratings table
-- ============================================================
-- PK is (movie_id), which covers the JOIN ON r.movie_id = m.id.
--
-- servlets.MoviesServlet: ORDER BY r.rating ASC/DESC
-- A standalone index on rating helps when rating is the primary sort key.
CREATE INDEX idx_ratings_rating ON ratings (rating);


-- ============================================================
-- customers table
-- ============================================================

-- servlets.LoginServlet / servlets.OrderServlet: WHERE email = ?
-- email is not the PK (id is AUTO_INCREMENT), so this needs an index.
CREATE UNIQUE INDEX idx_customers_email ON customers (email);

-- servlets.OrderServlet: WHERE credit_card_id = ? OR (first_name = ? AND last_name = ?)
-- credit_card_id lookups for order placement
CREATE INDEX idx_customers_credit_card_id ON customers (credit_card_id);

-- servlets.OrderServlet: OR (first_name = ? AND last_name = ?) — customer lookup fallback
CREATE INDEX idx_customers_name ON customers (last_name, first_name);


-- ============================================================
-- sales table
-- ============================================================

-- FK lookups and potential order-history queries
CREATE INDEX idx_sales_customer_id ON sales (customer_id);
CREATE INDEX idx_sales_movie_id ON sales (movie_id);

-- If querying sales by date range (e.g., reports, analytics)
CREATE INDEX idx_sales_sale_date ON sales (sale_date);


-- ============================================================
-- credit_cards table
-- ============================================================
-- PK is (id). servlets.PaymentServlet also filters on first_name, last_name,
-- expiration alongside id, but since id is the PK the additional
-- columns just filter a single-row result — a composite index
-- would not improve performance. No extra index needed.


-- ============================================================
-- employees table
-- ============================================================
-- PK is (email). servlets.EmployeeLoginServlet uses WHERE email = ?.
-- Already fully covered by the PK. No extra index needed.
