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
    console.log(movie);

    // Populate the movie table
    // Find the empty table body by id "movie_table_body"
    let movieInfoElement = jQuery("#movie_info");
    movieInfoElement.append("<h3>" + movie["movie_title"] + " (" + movie["movie_year"] + ")</h3>");
    movieInfoElement.append("<p>Director: " + movie["movie_director"] + "</p>");
    movieInfoElement.append("<p>Rating: " + movie["movie_rating"] + "</p>");

    let movieTableBodyElement = jQuery("#movie_table_body");
    // Concatenate the html tags with resultData jsonObject to create table rows
    let rowHTML = "";
    rowHTML += "<tr>";
    rowHTML += "<th>" + movie["movie_title"] + "</th>";
    rowHTML += "<th>" + movie["movie_year"] + "</th>";
    rowHTML += "<th>" + movie["movie_director"] + "</th>";
    rowHTML += "<th>" + movie["genre"] + "</th>";
    let id_list = movie['stars_ids'].split(", ");
    console.log(id_list);
    let name_list = movie['stars_names'].split(", ");
    console.log(name_list);
    rowHTML += "<th>";
    rowHTML += "<span>";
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
    rowHTML += '</span>';
    rowHTML += "</th>";
    rowHTML += "<th>" + movie["movie_rating"] + "</th>";
    rowHTML += "</tr>";
    movieTableBodyElement.append(rowHTML);
    console.log("movie info: " + movieTableBodyElement);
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