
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

    console.log("handleResult: populating star info from resultData");

    // Populate the star table
    let starTableBodyElement = jQuery("#star_table_body");
    starTableBodyElement.empty();

    if (!resultData || resultData.length === 0) {
        starTableBodyElement.append('<tr><td colspan="4" class="text-center text-muted">No star found.</td></tr>');
        return;
    }

    let star = resultData[0];

    // Concatenate the HTML tags with resultData jsonObject to create table rows
    let rowHTML = "";
    rowHTML += "<tr>";
    rowHTML += "<td>" + '<a href="api/movie-list-back">' + "List" + '</a>' + "</td>";
    rowHTML += "<td>" + star["star_name"] + "</td>";
    rowHTML += "<td>" + (star["birth_year"] || "N/A") + "</td>";

    let movie_list = star["movie_titles"] ? star["movie_titles"].split("|") : [];
    let id_list = star["movie_ids"] ? star["movie_ids"].split("|") : [];

    rowHTML += "<td>";
    for (let i = 0; i < movie_list.length; i++) {
        rowHTML +=
            // Add a link to single-movie.html with id passed with GET url parameter
            '<a href="single-movie.html?id=' + encodeURIComponent(id_list[i]) + '">'
            + movie_list[i]
            + '</a>';
        if (i !== (movie_list.length - 1)) {
            rowHTML += ', ';
        }
    }
    rowHTML += "</td>";
    rowHTML += "</tr>";

    starTableBodyElement.append(rowHTML);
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
    url: "api/star?id=" + Id, // Setting request url, which is mapped by SingleStarServlet in SingleStarServlet.java
    success: (resultData) => handleResult(resultData) // Setting callback function to handle data returned successfully by the SingleStarServlet
});