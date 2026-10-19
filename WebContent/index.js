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
const STARTING_TITLES = ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9',
    'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J', 'K', 'L', 'M', 'N', '0', 'P', 'Q',
    'R', 'S', 'T', 'U', 'V', 'W', 'X', 'Y', 'Z'
]

function handleIndexResult(resultData) {
    console.log("handleIndexResult: populating movies table from resultData");

    // Populate the movie titles
    let titleList = "#title_list";
    let titleListElement = jQuery(titleList);
    let titleListHTML = "";
    for (const startingTitle of STARTING_TITLES) {
        titleListHTML += '<div class="col">' + '<a href="movies.html?starting=' + startingTitle + '&page=1">' + startingTitle + '</a> ' + '</div>'
    }
    titleListElement.append(titleListHTML);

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
        iconRowHTML += `<text class="fw-bold text-center" x="50%" y="50%" fill="#eceeef" dy=".3em">${resultData[i]["movie_title"]}</text>`;
        iconRowHTML += `<img src="https://thumb.wikimedia.org/wikipedia/commons/thumb/3/3f/Placeholder_view_vector.svg/330px-Placeholder_view_vector.svg.png?utm_source=it.wikipedia.org&utm_campaign=index&utm_content=thumbnail" 
                        alt="${resultData[i]["movie_title"]}" class="bd-placeholder-img card-img-top icon5" style="background-color: rgb(0 0 0 / 50%); object-fit: cover;" height="225" width="100%"/>`;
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