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

    // Use regular expression to find matched parameter value
    let regex = new RegExp("[?&]" + target + "(=([^&#]*)|&|#|$)"),
        results = regex.exec(url);
    if (!results) return null;
    if (!results[2]) return '';

    // Return the decoded parameter value
    return decodeURIComponent(results[2].replace(/\+/g, " "));
}

/**
 * Queries Wikipedia REST API summary endpoint for an image thumbnail.
 * @param {string} query
 * @returns {Promise<string|null>} image URL if found, or null
 */
async function fetchWikipediaImage(query) {
    if (!query || !query.trim()) return null;
    try {
        let endpoint = "https://en.wikipedia.org/api/rest_v1/page/summary/" + encodeURIComponent(query.trim());
        let resp = await fetch(endpoint, {
            headers: {
                "Accept": "application/json"
            }
        });
        if (resp.ok) {
            let data = await resp.json();
            if (data && data.thumbnail && data.thumbnail.source) {
                return data.thumbnail.source;
            }
        }
    } catch (e) {
        console.debug("Failed to fetch image from Wikipedia for:", query, e);
    }
    return null;
}

/**
 * Loads movie cover image asynchronously with fallback queries and graceful placeholder.
 * @param {string} title
 * @param {string|number} year
 */
async function loadMoviePoster(title, year) {
    let posterImg = document.getElementById("movie_poster");
    let placeholder = document.getElementById("movie_poster_placeholder");
    let placeholderText = document.getElementById("poster_placeholder_text");
    let caption = document.getElementById("poster_caption");

    if (caption && title) {
        caption.innerText = title;
    }

    if (!title || !title.trim()) {
        if (placeholderText) placeholderText.innerText = "No poster available";
        return;
    }

    let cleanTitle = title.trim();
    let candidates = [
        cleanTitle,
        cleanTitle + " (" + year + " film)",
        cleanTitle + " (film)"
    ];

    let foundUrl = null;
    for (let candidate of candidates) {
        foundUrl = await fetchWikipediaImage(candidate);
        if (foundUrl) break;
    }

    if (foundUrl && posterImg) {
        posterImg.onload = function () {
            posterImg.style.display = "block";
            if (placeholder) placeholder.style.display = "none";
        };
        posterImg.onerror = function () {
            posterImg.style.display = "none";
            if (placeholder) placeholder.style.display = "flex";
            if (placeholderText) placeholderText.innerText = "No cover image available";
        };
        posterImg.src = foundUrl;
    } else {
        if (placeholderText) placeholderText.innerText = "No cover image available";
    }
}

/**
 * Loads actor headshot asynchronously with graceful placeholder.
 * @param {string} actorName
 * @param {string} imgId
 * @param {string} placeholderId
 */
async function loadActorPhoto(actorName, imgId, placeholderId) {
    if (!actorName || !actorName.trim()) return;

    let imgEl = document.getElementById(imgId);
    let placeholderEl = document.getElementById(placeholderId);

    let photoUrl = await fetchWikipediaImage(actorName);
    if (photoUrl && imgEl) {
        imgEl.onload = function () {
            imgEl.style.display = "block";
            if (placeholderEl) placeholderEl.style.display = "none";
        };
        imgEl.onerror = function () {
            imgEl.style.display = "none";
            if (placeholderEl) placeholderEl.style.display = "flex";
        };
        imgEl.src = photoUrl;
    }
}

/**
 * Handles the data returned by the API, reads jsonObject and populates HTML elements
 * @param resultData jsonObject
 */
function handleResult(resultData) {
    console.log("handleResult: populating movie info from resultData");

    let movieTableBodyElement = jQuery("#movie_table_body");
    movieTableBodyElement.empty();

    let castCardsContainer = jQuery("#cast_cards_container");
    castCardsContainer.empty();

    if (!resultData || resultData.length === 0) {
        movieTableBodyElement.append('<tr><td colspan="8" class="text-center text-muted">No movie details found.</td></tr>');
        castCardsContainer.append('<div class="col-12 text-muted">No cast information available.</div>');
        let placeholderText = document.getElementById("poster_placeholder_text");
        if (placeholderText) placeholderText.innerText = "Movie not found";
        return;
    }

    let movie = resultData[0];

    // Update page heading
    if (movie["movie_title"]) {
        jQuery("#movie_page_title").text(movie["movie_title"]);
    }

    // Trigger asynchronous poster lookup
    loadMoviePoster(movie["movie_title"], movie["movie_year"]);

    // Concatenate the html tags with resultData jsonObject to create table rows
    let rowHTML = "";
    rowHTML += "<tr>";
    rowHTML += "<td>" + '<a href="api/movie-list-back" class="btn btn-sm btn-outline-secondary">' + "List" + '</a>' + "</td>";
    rowHTML += "<td class='fw-semibold'>" + (movie["movie_title"] || "") + "</td>";
    rowHTML += "<td>" + (movie["movie_year"] || "") + "</td>";
    rowHTML += "<td>" + (movie["movie_director"] || "") + "</td>";

    // genres linked to their browsing page
    let genre_list = movie["genre"] ? movie["genre"].split(", ") : [];
    rowHTML += "<td>";
    for (let i = 0; i < genre_list.length; i++) {
        if (!genre_list[i]) continue;
        rowHTML += '<a href="movies.html?genre=' + encodeURIComponent(genre_list[i]) + '" class="badge bg-secondary text-decoration-none me-1">'
            + genre_list[i] + '</a>';
    }
    rowHTML += "</td>";

    // stars linked to single-star page
    let id_list = movie['stars_ids'] ? movie['stars_ids'].split(", ") : [];
    let name_list = movie['stars_names'] ? movie['stars_names'].split(", ") : [];
    rowHTML += "<td>";
    for (let i = 0; i < id_list.length; i++) {
        if (!name_list[i]) continue;
        rowHTML += '<a href="single-star.html?id=' + encodeURIComponent(id_list[i]) + '" class="text-decoration-none">'
            + name_list[i]
            + '</a>';
        if (i !== (id_list.length - 1)) {
            rowHTML += ', ';
        }
    }
    rowHTML += "</td>";

    // rating with star badge
    let ratingVal = movie["movie_rating"] !== null && movie["movie_rating"] !== undefined ? movie["movie_rating"] : "N/A";
    rowHTML += "<td><span class='badge bg-warning text-dark'>" + ratingVal + "</span></td>";

    // cart controls
    rowHTML += '<td>' +
        '<div class="input-group input-group-sm" style="min-width: 140px;">' +
        '<input type="number" id="quantity" value="1" min="1" class="form-control" style="max-width: 60px;" />' +
        '<button id="add_to_cart_btn" class="btn btn-primary">Add to Cart</button>' +
        '</div>' +
        '</td>';
    rowHTML += "</tr>";
    movieTableBodyElement.append(rowHTML);

    // Populate Cast Cards with headshot images
    if (name_list.length === 0 || (name_list.length === 1 && !name_list[0])) {
        castCardsContainer.append('<div class="col-12 text-muted">No cast information available for this movie.</div>');
    } else {
        for (let i = 0; i < name_list.length; i++) {
            let starName = name_list[i];
            let starId = id_list[i] || "";
            if (!starName) continue;

            let imgId = "actor_img_" + i;
            let placeholderId = "actor_placeholder_" + i;

            let cardHTML = `
                <div class="col">
                    <div class="card h-100 shadow-sm border-0 text-center">
                        <div class="bg-secondary-subtle position-relative overflow-hidden rounded-top d-flex align-items-center justify-content-center" style="height: 150px;">
                            <img id="${imgId}" src="" alt="${starName}" class="img-fluid rounded-top" style="height: 100%; width: 100%; object-fit: cover; display: none;">
                            <div id="${placeholderId}" class="d-flex flex-column align-items-center justify-content-center text-secondary h-100 w-100">
                                <svg xmlns="http://www.w3.org/2000/svg" width="40" height="40" fill="currentColor" class="bi bi-person-fill" viewBox="0 0 16 16">
                                    <path d="M3 14s-1 0-1-1 1-4 6-4 6 3 6 4-1 1-1 1zm5-6a3 3 0 1 0 0-6 3 3 0 0 0 0 6"/>
                                </svg>
                            </div>
                        </div>
                        <div class="card-body p-2 d-flex flex-column justify-content-center">
                            <a href="single-star.html?id=${encodeURIComponent(starId)}" class="small fw-bold text-decoration-none text-truncate" title="${starName}">
                                ${starName}
                            </a>
                        </div>
                    </div>
                </div>
            `;
            castCardsContainer.append(cardHTML);

            // Fetch actor photo asynchronously
            loadActorPhoto(starName, imgId, placeholderId);
        }
    }

    // Add to cart button click handler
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
 * Once this .js is loaded, following scripts will be executed by the browser
 */
let Id = getParameterByName('id');

jQuery.ajax({
    dataType: "json",
    method: "GET",
    url: "api/movie?id=" + Id,
    success: (resultData) => handleResult(resultData),
    error: (jqXHR) => {
        console.error("Failed to fetch movie data", jqXHR);
        handleResult([]);
    }
});
