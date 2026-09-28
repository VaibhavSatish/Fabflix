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
    let star = resultData[0];
    console.log(star);

    // Populate the star table
    // Find the empty table body by id "star_table_body"
    let StarInfoElement = jQuery("#star_info");
    StarInfoElement.append("<h3>" + star["star_name"] + "</h3>");
    StarInfoElement.append("<p>Birthday: " + (star["birth_year"] || "N/A") + "</p>");
    StarInfoElement.append("<p>Movies: " + star["movie_title"] + "</p>");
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