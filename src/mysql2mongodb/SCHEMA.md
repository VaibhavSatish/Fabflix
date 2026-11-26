## MongoDB Schemas

### Movies Collection 
```json
{
    "_id": "AAd10",
    "title": "Shrek",
    "year": 2000,
    "director": "Adams",
    "rating": null,
    "genres": [],
    "stars": [
      { "id": "nm9427527", "name": "Leon Greene", "birthYear": 1970 },
      { "id": "nm9423150", "name": "Vicki Jenson", "birthYear": 1919 },
      { "id": "nm9424681", "name": "Cameron Diaz", "birthYear": null },
      { "id": "nm9425207", "name": "Kathleen Freeman", "birthYear": null }
    ]
}
```


### User Collection

```json
{
  "_id": "integer",
  "first_name": "string",
  "last_name": "string",
  "address": "string",
  "email": "string",
  "password": "string",
  "credit_cards": [
    {
      "credit_card_id": "string",
      "cardholder_first_name": "James",
      "cardholder_last_name": "Brown", 
      "expiration_date": "date"
    }
  ],
  "sales": [
    {
      "sales_id": "number",
      "movie_id": "string",
      "movie_title": "string",
      "sales_date": "date",
      "quantity": "number (default 1)"
    }
  ]
}
```

### Unlinked Credit Cards Collection 
```json
{
  "_id": "755010",
  "cardholder_first_name": "string",
  "cardholder_last_name": "string",
  "expiration_date": "date"
}
```

### Employee Collection
```json
{
  "_id": "email (string)",
  "password": "string",
  "fullname": "string"
}
```

### Stars Collection
```json
 {
    "_id": "nm0000099",
    "name": "Patricia Arquette",
    "birthYear": 1968,
    "movies": [
      { "id": "tt0318049", "title": "Searching for Debra Winger" },
      { "id": "tt0286493", "title": "The Badge" }
    ]
}
```



