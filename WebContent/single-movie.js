
/**
 * Retrieve parameter from request URL, matching by parameter name
 * @param target String
 * @returns {*}
 */
function getParameterByName(target) {
    // Get request URL
    let url = window.location.href;
    // Encode target parameter name to url encoding
    target = target.replace(/[\[\]]/g, "\\$&");

    // Ues regular expression to find matched parameter value
    let regex = new RegExp("[?&]" + target + "(=([^&#]*)|&|#|$)"),
        results = regex.exec(url);
    if (!results) return null;
    if (!results[2]) return '';

    // Return the decoded parameter value
    return decodeURIComponent(results[2].replace(/\+/g, " "));
}

/**
 * Handles the data returned by the API, read the jsonObject and populate data into html elements
 * @param resultData jsonObject
 */

function handleResult(resultData) {

    console.log("handleResult: populating movie info from resultData");
    let movie = resultData[0];

    // Populate the movie table
    let movieTableBodyElement = jQuery("#movie_table_body");
    movieTableBodyElement.empty();

    if (!resultData || resultData.length === 0) {
        movieTableBodyElement.append('<tr><td colspan="7" class="text-center text-muted">No movie details found.</td></tr>');
        return;
    }
    // Concatenate the html tags with resultData jsonObject to create table rows
    let rowHTML = "";
    rowHTML += "<tr>";
    rowHTML += "<td>" + '<a href="api/movie-list-back">' + "List" + '</a>' + "</td>";
    rowHTML += "<td>" + movie["movie_title"] + "</td>";
    rowHTML += "<td>" + movie["movie_year"] + "</td>";
    rowHTML += "<td>" + movie["movie_director"] + "</td>";

    // genres are now linked to their browsing page
    let genre_list = movie["genre"].split(", ");
    rowHTML += "<td>";
    for (let i = 0; i < genre_list.length; i++) {
        rowHTML += '<a href="movies.html?genre=' + encodeURIComponent(genre_list[i]) + '">'
            + genre_list[i] + '</a>';
        if (i !== (genre_list.length - 1)) {
            rowHTML += ', ';
        }
    }
    rowHTML += "</td>";

    let id_list = movie['stars_ids'].split(", ");
    let name_list = movie['stars_names'].split(", ");
    rowHTML += "<td>";
    for (let i = 0; i < id_list.length; i++) {
        rowHTML +=
            // Add a link to single-movie.html with id passed with GET url parameter
            '<a href="single-star.html?id=' + id_list[i] + '">'
            + name_list[i]
            + '</a>';
        if ( i !== (id_list.length - 1) ) {
            rowHTML += ', ';
        }



    }
    rowHTML += "</td>";
    rowHTML += "<td>" + movie["movie_rating"] + "</td>";
    rowHTML += '<td>' +
        '<input type="number" id="quantity" value="1" min="1" style="width: 50px; margin-right: 5px;" />' +
        '<button id="add_to_cart_btn" class="btn btn-primary">Add to Cart</button>' +
        '</td>';
    rowHTML += "</tr>";
    movieTableBodyElement.append(rowHTML);
    jQuery("#add_to_cart_btn").click(function () {
        let movieTitle = movie["movie_title"];
        let quantity = jQuery("#quantity").val();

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
 * Once this .js is loaded, following scripts will be executed by the browser\
 */

// Get id from URL
let Id = getParameterByName('id');

// Makes the HTTP GET request and registers on success callback function handleResult


jQuery.ajax({
    dataType: "json",  // Setting return data type
    method: "GET",// Setting request method
    url: "api/movie?id=" + Id, // Setting request url, which is mapped by SingleMovieServlet in SingleMoviePage.java
    success: (resultData) => handleResult(resultData) // Setting callback function to handle data returned successfully by the SingleMovieServlet
});