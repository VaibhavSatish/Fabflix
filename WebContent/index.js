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
function handleIndexResult(resultData) {
    console.log("handleIndexResult: populating movies table from resultData");

    // Populate the star table
    // Find the empty table body by id "movie_table_body"



    // Iterate through resultData, no more than 6 entries
    for (let i = 0; i < Math.min(6, resultData.length); i++) {
        let iconBody = `#icon${i}`;
        let cardText = `#details${i}`;
        let viewButton = `#view${i}`;
        let ratingText =   `#rating${i}`;

        let iconBodyElement = jQuery(iconBody);
        let cardTextElement = jQuery(cardText);
        let viewButtonElement = jQuery(viewButton);
        let ratingTextElement = jQuery(ratingText);


        let iconRowHTML = "";
        let cardRowHTML = "";
        let viewRowHTML = "";
        let ratingRowHTML = "";

        // Concatenate the HTML tags with resultData jsonObject
        iconRowHTML += `<title>${resultData[i]["movie_title"]}</title>`;
        iconRowHTML += '<rect width="100%" height="100%" fill="#55595c"></rect>';
        iconRowHTML += `<text x="50%" y="50%" fill="#eceeef" dy=".3em">${resultData[i]["movie_title"]}</text>`;
        cardRowHTML += 'Genres: ';
        let movie_genres = resultData[i]["movie_genres"].split(', ');

        for (let j = 0; j < movie_genres.length; j++) {
            cardRowHTML += movie_genres[j];
            if (j + 1 !== movie_genres.length) {
                cardRowHTML += ', ';
            }

        }
        cardRowHTML += '<br /> Stars: ';
        let movie_stars = resultData[i]["movie_stars"].split(', ');

        for (let j = 0; j < movie_stars.length; j++) {

            cardRowHTML += movie_stars[j];
            if (j + 1 !== movie_stars.length) {
                cardRowHTML += ', ';
            }

        }
        viewRowHTML += `<button type="button" class="btn btn-sm btn-outline-secondary"` + ` onclick="window.location.href=` + `'single-movie.html?id=${resultData[i]['movie_id']}';">` + `View</button>`;
        ratingRowHTML += `<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="currentColor" style="vertical-align: -5px;">
                    <path d="M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z"/>
                  </svg>`;
        ratingRowHTML += `${resultData[i]["movie_rating"]}`;

        // Append the row created to the table body, which will refresh the page

        iconBodyElement.append(iconRowHTML);
        cardTextElement.append(cardRowHTML);
        viewButtonElement.append(viewRowHTML);
        ratingTextElement.append(ratingRowHTML);
    }
}


/**
 * Once this .js is loaded, following scripts will be executed by the browser
 */

// Makes the HTTP GET request and registers on success callback function handleStarResult
jQuery.ajax({
    dataType: "json", // Setting return data type
    method: "GET", // Setting request method
    url: "api/movies", // Setting request url, which is mapped by StarsServlet in Stars.java
    success: (resultData) => handleIndexResult(resultData) // Setting callback function to handle data returned successfully by the StarsServlet
});