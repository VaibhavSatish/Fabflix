
/**
 * This example is following frontend and backend separation.
 *
 * Before this .js is loaded, the HTML skeleton is created.
 *
 * This .js performs two steps:
 *      1. Use jQuery to talk to backend API to get the JSON data.
 *      2. Populate the data to correct HTML elements.
 */


/**
 * Handles the data returned by the API, read the jsonObject and populate data into HTML elements
 * @param resultData jsonObject
 */
function handleMoviesResult(resultData) {
    console.log("handleMoviesResult: populating movies table from resultData");

    // Populate the star table
    // Find the empty table body by id "movie_table_body"
    let movieTableBodyElement = jQuery("#movie_table_body");

    // Iterate through resultData, no more than 20 entries
    for (let i = 0; i < resultData.length; i++) {

        // Concatenate the HTML tags with resultData jsonObject
        let rowHTML = "";
        rowHTML += "<tr>";
        rowHTML +=
            "<td>" +
            // Add a link to single-movie.html with id passed with GET url parameter
            '<a href="single-movie.html?id=' + resultData[i]['movie_id'] + '">'
            + resultData[i]["movie_title"] +     // display movie_title for the link text
            '</a>' +
            "</td>";
        rowHTML += "<td>" + resultData[i]["movie_year"] + "</td>";
        rowHTML += "<td>" + resultData[i]["movie_director"] + "</td>";
        rowHTML += "<td>";
        let movie_genres = resultData[i]["movie_genres"].split(', ');

        for (let j = 0; j < movie_genres.length; j++) {
            rowHTML += movie_genres[j];
            if (j + 1 !== movie_genres.length) {
                rowHTML += ', ';
            }

        }
        rowHTML += "</td>";
        rowHTML += "<td>";
        let movie_stars = resultData[i]["movie_stars"].split(', ');

        for (let j = 0; j < movie_stars.length; j++) {

            rowHTML += movie_stars[j];
            if (j + 1 !== movie_stars.length) {
                rowHTML += ', ';
            }

        }
        rowHTML += "</td>";
        rowHTML += "<td>" + resultData[i]["movie_rating"] + "</td>";
        rowHTML += '<td>' +
            '<input type="number" id="qty_' + i + '" value="1" min="1" style="width: 50px; margin-right: 5px;" />' +
            '<button class="btn btn-primary add-to-cart-btn" data-index="' + i + '" data-movie-title="' + resultData[i]["movie_title"] + '">Add to Cart</button>' +
            '</td>';
        rowHTML += "</tr>";

        movieTableBodyElement.append(rowHTML);
    }
    movieTableBodyElement.on("click", ".add-to-cart-btn", function () {
            let movieTitle = jQuery(this).attr("data-movie-title");
            let index = jQuery(this).attr("data-index");
            let quantity = jQuery("#qty_" + index).val();

            jQuery.ajax({
                dataType: "json",
                method: "GET",
                url: "api/cart?newItem=" + encodeURIComponent(movieTitle) + "&quantity=" + quantity,
                success: (result) => {
                    console.log("Added to cart successfully", result);
                    alert('Successfully added ' + quantity + ' of "' + movieTitle + '" to cart!');
                },
                error: (jqXHR) => {
                    if (jqXHR.status === 401) {
                        window.location.href = "login.html";
                        return;
                    }
                    console.error("Failed to add to cart", jqXHR);
                }
            });
        });
}


/**
 * Once this .js is loaded, following scripts will be executed by the browser
 */

// Makes the HTTP GET request and registers on success callback function handleStarResult


jQuery.ajax({
    dataType: "json", // Setting return data type
    method: "GET", // Setting request method
    url: "api/movies", // Setting request url, which is mapped by StarsServlet in Stars.java
    success: (resultData) => handleMoviesResult(resultData) // Setting callback function to handle data returned successfully by the StarsServlet
});