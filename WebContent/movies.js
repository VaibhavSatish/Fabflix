/**
 * This example is following frontend and backend separation.
 * Before this .js is loaded, the HTML skeleton is created.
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

    let movieTableBodyElement = jQuery("#movie_table_body");
    movieTableBodyElement.empty();

    // Iterate through resultData, no more than 20 entries
    for (let i = 0; i < resultData.length; i++) {

        let rowHTML = "";
        rowHTML += "<tr>";
        rowHTML +=
            "<td>" +
            '<a href="single-movie.html?id=' + resultData[i]['movie_id'] + '">'
            + resultData[i]["movie_title"] +
            '</a>' +
            "</td>";
        rowHTML += "<td>" + resultData[i]["movie_year"] + "</td>";
        rowHTML += "<td>" + resultData[i]["movie_director"] + "</td>";
        rowHTML += "<td>";
        let movie_genres = resultData[i]["movie_genres"].split(', ');

        // hyperlinking movie genres from list view
        for (let j = 0; j < movie_genres.length; j++) {
            rowHTML += '<a href="movies.html?genre=' +
                encodeURIComponent(movie_genres[j]) + '">' + movie_genres[j] + '</a>';
            if (j + 1 !== movie_genres.length) {
                rowHTML += ', ';
            }
        }
        rowHTML += "</td>";
        rowHTML += "<td>";
        let movie_stars = resultData[i]["movie_stars"].split(', ');
        let movie_star_ids = resultData[i]["movie_star_ids"].split(', ');

        // hyperlinking movie stars from list view
        for (let j = 0; j < movie_stars.length; j++) {
            rowHTML += '<a href="single-star.html?id=' + movie_star_ids[j] + '">' +
                movie_stars[j] + '</a>';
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


    // pagination logic
    let urlParams = new URLSearchParams(window.location.search);
    let pageParam = urlParams.get('page');

    if (pageParam !== null) {
        let page = parseInt(pageParam) || 1;


        let paginationContainer = jQuery("#pagination_container");
        paginationContainer.show();


        jQuery("#current_page_label").text("Page " + page);


        function getPageUrl(targetPage) {
            let params = new URLSearchParams(window.location.search);
            params.set('page', targetPage);
            return window.location.pathname + '?' + params.toString();
        }


        let prevButton = jQuery("#prev_button");
        if (page <= 1) {
            prevButton.addClass("disabled");
            prevButton.attr("href", "#");
        } else {
            prevButton.removeClass("disabled");
            prevButton.attr("href", getPageUrl(page - 1));
        }


        let nextButton = jQuery("#next_button");
        if (resultData.length < 20) {
            nextButton.addClass("disabled");
            nextButton.attr("href", "#");
        } else {
            nextButton.removeClass("disabled");
            nextButton.attr("href", getPageUrl(page + 1));
        }
    }
}

/**
 * Once this .js is loaded, following scripts will be executed by the browser
 */
let queryString = window.location.search;


// Makes the HTTP GET request and passes query parameters to backend API
jQuery.ajax({
    dataType: "json",
    method: "GET",
    url: "api/movies" + queryString,
    success: (resultData) => handleMoviesResult(resultData)
});