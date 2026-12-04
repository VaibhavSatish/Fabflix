USE moviedb;

DROP PROCEDURE IF EXISTS add_movie;

DELIMITER $$

CREATE PROCEDURE add_movie(
    IN p_title VARCHAR(100),
    IN p_year INTEGER,
    IN p_director VARCHAR(100),
    IN p_star_name VARCHAR(100),
    IN p_genre_name VARCHAR(32),
    IN p_rating FLOAT,
    OUT p_message VARCHAR(1000)
)
BEGIN
    DECLARE v_movie_id VARCHAR(10);
    DECLARE v_star_id VARCHAR(10);
    DECLARE v_genre_id INTEGER;
    DECLARE v_max_movie INTEGER;
    DECLARE v_max_star INTEGER;
    DECLARE v_star_created TINYINT DEFAULT 0;
    DECLARE v_genre_created TINYINT DEFAULT 0;

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
        BEGIN
            ROLLBACK;
            SET p_message = 'Failed to add movie. No changes were made.';
        END;

    START TRANSACTION;

    -- Rating is now optional, removed from mandatory check
    IF p_title IS NULL OR TRIM(p_title) = ''
        OR p_year IS NULL
        OR p_director IS NULL OR TRIM(p_director) = ''
        OR p_star_name IS NULL OR TRIM(p_star_name) = ''
        OR p_genre_name IS NULL OR TRIM(p_genre_name) = '' THEN
        SET p_message = 'All required fields must be provided: title, year, director, star name, and genre name.';
        ROLLBACK;
        -- Validate rating only if it is provided
    ELSEIF p_rating IS NOT NULL AND (p_rating < 0 OR p_rating > 10) THEN
        SET p_message = 'Rating must be between 0 and 10.';
        ROLLBACK;
    ELSE
        SET v_movie_id = (
            SELECT id
            FROM movies
            WHERE title = p_title AND year = p_year AND director = p_director
            LIMIT 1
        );

        IF v_movie_id IS NOT NULL THEN
            SET p_message = CONCAT(
                    'Duplicate movie. A movie with the same title, year, and director already exists (id=',
                    v_movie_id,
                    '). No changes were made.'
                            );
            ROLLBACK;
        ELSE
            SET v_max_movie = (
                SELECT IFNULL(MAX(CAST(SUBSTRING(id, 3) AS UNSIGNED)), 0)
                FROM movies
                WHERE id REGEXP '^tt[0-9]+$'
            );
            SET v_movie_id = CONCAT('tt', LPAD(v_max_movie + 1, 7, '0'));

            INSERT INTO movies (id, title, year, director)
            VALUES (v_movie_id, p_title, p_year, p_director);

            -- Only insert into ratings if a rating was supplied
            IF p_rating IS NOT NULL THEN
                INSERT INTO ratings (movie_id, rating, vote_count)
                VALUES (v_movie_id, p_rating, 0);
            END IF;

            SET v_star_id = (
                SELECT id
                FROM stars
                WHERE name = p_star_name
                LIMIT 1
            );

            IF v_star_id IS NULL THEN
                SET v_max_star = (
                    SELECT IFNULL(MAX(CAST(SUBSTRING(id, 3) AS UNSIGNED)), 0)
                    FROM stars
                    WHERE id REGEXP '^nm[0-9]+$'
                );
                SET v_star_id = CONCAT('nm', LPAD(v_max_star + 1, 7, '0'));
                INSERT INTO stars (id, name, birth_year)
                VALUES (v_star_id, p_star_name, NULL);
                SET v_star_created = 1;
            END IF;

            INSERT INTO stars_in_movies (star_id, movie_id)
            VALUES (v_star_id, v_movie_id);

            SET v_genre_id = (
                SELECT id
                FROM genres
                WHERE name = p_genre_name
                LIMIT 1
            );

            IF v_genre_id IS NULL THEN
                INSERT INTO genres (name) VALUES (p_genre_name);
                SET v_genre_id = LAST_INSERT_ID();
                SET v_genre_created = 1;
            END IF;

            INSERT INTO genres_in_movies (genre_id, movie_id)
            VALUES (v_genre_id, v_movie_id);

            COMMIT;

            SET p_message = CONCAT(
                    'Movie added with id ', v_movie_id, '. ',
                    IF(v_star_created = 1,
                       CONCAT('Created new star ', v_star_id, '. '),
                       CONCAT('Linked existing star ', v_star_id, '. ')),
                    IF(v_genre_created = 1,
                       CONCAT('Created new genre ', v_genre_id, '.'),
                       CONCAT('Linked existing genre ', v_genre_id, '.'))
                            );
        END IF;
    END IF;
END$$

DELIMITER ;