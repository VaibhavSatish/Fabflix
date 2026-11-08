## How to parse data

### Mains243.xml (Main32.dtd)
| SQL Table      | Raw Data to be parsed                                           |
|----------------|-----------------------------------------------------------------|
| Movies         | fid -> movie_id, dirname -> director, t -> title, date -> year  |
| Stars          | (Where dirk = A): dirid -> star_id, dirn -> name                |
| Genres         | cat -> genre_id, cattext -> genre_name                          |
| StarsInMovies  | fid -> movie_id, (Where dirk = A) dirid -> star_id              |
| GenresInMovies | fid -> movie_id, cat -> genre_id                                |

### Casts124.xml (Cast93.dtd)
| SQL Table      | Raw Data to be parsed                                            |
|----------------|------------------------------------------------------------------|
| Movies         | f -> id, t -> title                                              |
| Stars          | a -> name (actor/star stage name), life -> birth/debut/life info |
| Genres         | Not present in this file                                         |
| StarsInMovies  | f -> movie_id, a -> star_id / actor name                         |
| GenresInMovies | Not present in this file                                         |

### Actors63.xml (Actor6.dtd)
| SQL Table      | Raw Data to be parsed                |
|----------------|--------------------------------------|
| Movies         | Not present in the file              |
| Stars          | stagename -> name, dob -> birth_year |
| Genres         | Not present in this file             |
| StarsInMovies  | Not present in the file              |
| GenresInMovies | Not present in this file             |


### Inconsistencies 
For the Actors63.xml, I accounted for any `empty dob` and `n.a` by replacing it with null. Additionally, if the dob is `195x` or `1965+`, 
for example, it is replaced with null as the date is not certain.
If the stagename, had special accent marks, these will be removed. If the stage name has a suffix (i.e. `jr` it is standardize to `jr.`). 
Additionally, any situation of `SnakeCase` gets split into seperate words `Snake Case`. Nicknames are also standardized as `Hello 'cs122b' World`.

For the Casts124.xml, I accounted for the following inconsistencies:
- **Empty or Missing Actors (`<a>`)**: Any `<m>` entry missing the actor tag `<a>` or containing empty/whitespace-only text (such as `<a></a>` or `<a/>`) is discarded, as an association cannot be formed without a valid actor.
- **Placeholder / Unknown Actors (`sa`, `none`, etc.)**: As defined in `cast93.dtd`, `sa` is used for "some actor" when the actor is unknown but the role is deemed important. In `casts124.xml`, numerous placeholder entries exist, including `sa`, `s a`, `s.a.`, `a s`, `none`, `no_actor`, `no\_actor`, `unknown`, `n.a.`, `n/a`, and `sr`. These entries are identified and skipped so they do not pollute the database with dummy star records or invalid associations.
- **Whitespace, Line Breaks, and Carriage Returns**: Film codes (`<f>`), titles (`<t>`), and actor names (`<a>`) are trimmed of leading/trailing whitespace, newlines, and tab characters.
- **Special Characters, LaTeX Accent Escapes, and Suffixes in Names**: Actor names in `casts124.xml` frequently contain LaTeX-style accent markup (e.g., `\'`, `\"`, `\~`, `\^`, `\`` in names such as `Jos\'e Ferrer`, `Hilde W\"orner`, or `Esm\'e Percy`), tildes used before suffixes or troupe names (e.g., `The Ritz~Brothers`, `Pat Harrington~jr.`, `Douglas Fairbanks~sr`), backticks in nicknames, and unspaced `jr`/`sr`. Standardized using `Helpers.formatName()` to strip LaTeX accent escapes, replace `~` with spaces, standardize suffixes to `Jr.` / `Sr.`, convert backticks to standard single quotes, split CamelCase / concatenated words, and collapse redundant whitespace.
- **Duplicate Cast Associations (`StarsInMovies`)**: The dataset contains redundant entries where the exact same actor is associated with the same film multiple times across `<filmc>` blocks (e.g. `ACa50` with `Frederick Valk`). Duplicate `(movieId, starId)` pairs are tracked via an in-memory set and filtered out to prevent duplicate key violations on `stars_in_movies(star_id, movie_id)`.
- **Movie and Star De-duplication**: The same movie (`<f>`) is repeated for every cast member, and actors appear across multiple movies. Movies are de-duplicated by film code `<f>` into `moviesList` (associating them with the director from `<dirfilms>`), and stars are tracked in an in-memory map by normalized name so that recurring appearances reuse the assigned `starId` rather than creating duplicate star entries.
