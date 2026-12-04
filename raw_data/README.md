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
If the stagename, had special accent marks, these will be removed. If the stage name has a suffix (i.e. `jr` it is standardizing to `jr.`). 
Finally, any situation of `PascalCase` gets split into separate words `Pascal Case`. Nicknames are also standardized as `Hello 'cs122b' World`.

For the Casts124.xml, I accounted for any empty or missing actors (`<a>`). Additionally, I remove any placeholder / unknown actors (`sa`, `none`).
In addition, I cleaned up any whitespace, line breaks, escape sequences, whitespace and carriage return.
Finally, I removed any duplicate cast entries by checking if pair is already in `starInMovies` set. 

For the Mains243.xml, I accounted for any empty or missing film IDs (`<fid>`), empty titles (`<t>`), or unknown title placeholders (`NKT`), skipping them as they lack required primary keys and titles.
Additionally, if the year is uncertain or non-numeric (such as `19yy`, `199x`, `196x`, `198`, or `196`), it is skipped as the release year is not a valid 4-digit date.
I also removed duplicate film entries by tracking previously seen IDs in a `seenFids` set.
For director information, some director records inconsistently use `<dirn>` instead of `<dirname>` within `<director>`, so I accounted for both tags (with a fallback to film-level directors).
For films containing an actor director (`<dirk>A</dirk>`), I mapped them to `Stars` and `StarsInMovies` using `dirid` and `dirn`.
Finally, I normalized category abbreviations (`<cat>`), textual categories (`<cattext>`), and compound genres (e.g. `Romt Comd`, `Dram Docu`) to standard genre names, de-duplicating associations in `genres_in_movies`. 
