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
| SQL Table      | Raw Data to be parsed                                                             |
|----------------|-----------------------------------------------------------------------------------|
| Movies         | f -> id, t -> title                                                               |
| Stars          | a -> name (actor/star stage name), life -> birth/debut/life info                  |
| Genres         | Not present in this file                                                          |
| StarsInMovies  | f -> movie_id, a -> star_id / actor name, p / r / rname -> role/character details |
| GenresInMovies | Not present in this file                                                          |

### Actors63.xml (Actor6.dtd)
| SQL Table      | Raw Data to be parsed                |
|----------------|--------------------------------------|
| Movies         | Not present in the file              |
| Stars          | stagename -> name, dob -> birth_year |
| Genres         | Not present in this file             |
| StarsInMovies  | Not present in the file              |
| GenresInMovies | Not present in this file             |


### Inconsistencies 
For the Actors63.xml, I accounted for any `empty dob` and `n.a` by replacing it with null. Additionally, if the dob is `195x`, 
for example, it is replaced with null as the date is not certain.