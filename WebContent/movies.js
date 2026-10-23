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
    if (!resultData || resultData.length === 0) {
        movieTableBodyElement.append('<tr><td colspan="7" class="text-center">No movies found.</td></tr>');
    }
    // Iterate through resultData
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
        // missing-data check
        if (resultData[i]["movie_genres"]) {
            let movie_genres = resultData[i]["movie_genres"].split(', ');
            for (let j = 0; j < movie_genres.length; j++) {
                rowHTML += '<a href="movies.html?genre=' + encodeURIComponent(movie_genres[j]) + '">' + movie_genres[j] + '</a>';
                if (j + 1 !== movie_genres.length) {
                    rowHTML += ', ';
                }
            }
        } else {
            rowHTML += "N/A";
        }
        rowHTML += "</td>";

        rowHTML += "<td>";
        if (resultData[i]["movie_stars"]) {
            let movie_stars = resultData[i]["movie_stars"].split(', ');
            let star_ids = resultData[i]["star_ids"].split(', ');
            for (let j = 0; j < movie_stars.length; j++) {
                rowHTML += '<a href="single-star.html?id=' + encodeURIComponent(star_ids[j]) + '">' + movie_stars[j] + '</a>';
                if (j + 1 !== movie_stars.length) {
                    rowHTML += ', ';
                }
            }
        } else {
            rowHTML += "N/A";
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

    // pagination logic
    let urlParams = new URLSearchParams(window.location.search);
    let pageParam = urlParams.get('page');
    let page = (pageParam !== null) ? (parseInt(pageParam) || 1) : 1;
    let paginationContainer = jQuery("#pagination_container");
    paginationContainer.show();
    jQuery("#current_page_label").text("Page " + page);

    let limitParam = urlParams.get('limit');
    let limit = limitParam !== null ? (parseInt(limitParam) || 25) : 25;

    function getPageUrl(targetPage) {
        let params = new URLSearchParams(window.location.search);
        params.set('page', targetPage.toString());
        params.set('limit', limit.toString());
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
    if (resultData.length < limit) {
        nextButton.addClass("disabled");
        nextButton.attr("href", "#");
    } else {
        nextButton.removeClass("disabled");
        nextButton.attr("href", getPageUrl(page + 1));
    }
}
/**
 * Syncs the dropdown UI with the current URL parameters on load.
 */
function syncSortDropdown() {
    let urlParams = new URLSearchParams(window.location.search);
    let firstSort = urlParams.get("firstSort");
    let firstOrder = urlParams.get("firstOrder");
    let secondSort = urlParams.get("secondSort");
    let secondOrder = urlParams.get("secondOrder");

    if (firstSort && firstOrder && secondSort && secondOrder) {
        let dropdownVal = firstSort + "_" + firstOrder + "_" + secondSort + "_" + secondOrder;
        jQuery("#sort_select").val(dropdownVal);
    } else {
        // Defaults to rating desc -> title asc if empty
        jQuery("#sort_select").val("rating_desc_title_asc");
    }
}

jQuery(document).ready(function () {
    syncSortDropdown();
    jQuery("#sort_select").on("change", function () {
        let selectedVal = jQuery(this).val();
        let params = new URLSearchParams(window.location.search);

        let parts = selectedVal.split("_");
        params.set("firstSort", parts[0]);
        params.set("firstOrder", parts[1]);
        params.set("secondSort", parts[2]);
        params.set("secondOrder", parts[3]);
        params.set("page", "1"); // Reset to page 1 on new sort

        window.location.href = window.location.pathname + "?" + params.toString();
    });
    // Sync limit dropdown UI to URL parameter on page load
    let limitSelect = jQuery("#limit_select");
    let urlParams = new URLSearchParams(window.location.search);
    if (urlParams.has("limit")) {
        limitSelect.val(urlParams.get("limit"));
    }

// Handle Page Size (N) Change
    limitSelect.on("change", function () {
        let selectedLimit = jQuery(this).val();
        let params = new URLSearchParams(window.location.search);

        params.set("limit", selectedLimit);
        params.set("page", "1"); // Always reset to page 1 when changing page size

        window.location.href = window.location.pathname + "?" + params.toString();
    });
    jQuery("#movie_table_body").on("click", ".add-to-cart-btn", function () {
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
    /**
     * Once this .js is loaded, following scripts will be executed by the browser
     */
    let queryString = window.location.search;

    // Makes the HTTP GET request and passes query parameters to backend API
    jQuery.ajax({
        dataType: "json",
        method: "GET",
        url: "api/movies" + queryString,
        success: (resultData) => handleMoviesResult(resultData),
        error: (jqXHR) => {
            console.error("Failed to fetch movies:", jqXHR);
            jQuery("#movie_table_body").html('<tr><td colspan="7" class="text-center text-danger">Error retrieving movies from server.</td></tr>');
        }
    });
});


