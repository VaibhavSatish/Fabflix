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

// Genre fallback image map with high-resolution cinematic photography
const GENRE_PLACEHOLDER_IMAGES = {
    "Action": "https://images.unsplash.com/photo-1534447677768-be436bb09401?auto=format&fit=crop&w=600&q=80",
    "Adventure": "https://images.unsplash.com/photo-1506744038136-46273834b3fb?auto=format&fit=crop&w=600&q=80",
    "Animation": "https://images.unsplash.com/photo-1578632767115-351597cf2477?auto=format&fit=crop&w=600&q=80",
    "Comedy": "https://images.unsplash.com/photo-1514306191717-452ec28c7814?auto=format&fit=crop&w=600&q=80",
    "Crime": "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?auto=format&fit=crop&w=600&q=80",
    "Documentary": "https://images.unsplash.com/photo-1534177616072-ef7dc120449d?auto=format&fit=crop&w=600&q=80",
    "Drama": "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?auto=format&fit=crop&w=600&q=80",
    "Family": "https://images.unsplash.com/photo-1578632767115-351597cf2477?auto=format&fit=crop&w=600&q=80",
    "Fantasy": "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?auto=format&fit=crop&w=600&q=80",
    "History": "https://images.unsplash.com/photo-1461360370896-922624d12aa1?auto=format&fit=crop&w=600&q=80",
    "Horror": "https://images.unsplash.com/photo-1509248961158-e54f6934749c?auto=format&fit=crop&w=600&q=80",
    "Music": "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?auto=format&fit=crop&w=600&q=80",
    "Musical": "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?auto=format&fit=crop&w=600&q=80",
    "Mystery": "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?auto=format&fit=crop&w=600&q=80",
    "Romance": "https://images.unsplash.com/photo-1518199266791-5375a83190b7?auto=format&fit=crop&w=600&q=80",
    "Sci-Fi": "https://images.unsplash.com/photo-1518709268805-4e9042af9f23?auto=format&fit=crop&w=600&q=80",
    "Thriller": "https://images.unsplash.com/photo-1509198397868-475647b2a1e5?auto=format&fit=crop&w=600&q=80",
    "War": "https://images.unsplash.com/photo-1534447677768-be436bb09401?auto=format&fit=crop&w=600&q=80",
    "Western": "https://images.unsplash.com/photo-1506744038136-46273834b3fb?auto=format&fit=crop&w=600&q=80"
};

const DEFAULT_POSTER_IMAGE = "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?auto=format&fit=crop&w=600&q=80";

function getGenrePlaceholder(genres) {
    if (genres) {
        let list = Array.isArray(genres) ? genres : genres.split(', ');
        for (let g of list) {
            let trimmed = g.trim();
            if (GENRE_PLACEHOLDER_IMAGES[trimmed]) {
                return GENRE_PLACEHOLDER_IMAGES[trimmed];
            }
        }
    }
    return DEFAULT_POSTER_IMAGE;
}

const OMDB_API_KEYS = ["trilogy", "b77d611b", "7c4b4d8d"];

/**
 * Tests whether an image URL can actually be loaded and rendered by the browser.
 * Rejects 404s, CORS failures, and broken images.
 */
function testImageUrl(url) {
    return new Promise((resolve) => {
        if (!url || url === "N/A" || typeof url !== "string" || !url.startsWith("http")) {
            resolve(null);
            return;
        }
        let img = new Image();
        img.referrerPolicy = "no-referrer";
        let timer = setTimeout(() => {
            img.onload = null;
            img.onerror = null;
            resolve(null);
        }, 2500);

        img.onload = () => {
            clearTimeout(timer);
            if (img.naturalWidth > 1 && img.naturalHeight > 1) {
                resolve(url);
            } else {
                resolve(null);
            }
        };
        img.onerror = () => {
            clearTimeout(timer);
            resolve(null);
        };
        img.src = url;
    });
}

/**
 * Multi-tier poster search: IMDb Suggestion API, OMDb API (tested), and MediaWiki Search.
 * @param {string} movieId
 * @param {string} title
 * @param {string|number} year
 * @returns {Promise<string|null>} verified image URL or null
 */
async function fetchMoviePoster(movieId, title, year) {
    if (!title || !title.trim()) return null;
    let cleanTitle = title.trim();

    // 1. Try IMDb Suggestion API with title & year matching (high accuracy & active CDN)
    try {
        let clean = cleanTitle.toLowerCase().replace(/[^a-z0-9 ]/g, "").replace(/\s+/g, "_");
        if (clean && clean.length > 0) {
            let firstChar = clean[0];
            let urls = [
                `https://v3.sg.media-imdb.com/suggestion/x/${encodeURIComponent(clean)}.json`,
                `https://v3.sg.media-imdb.com/suggestion/titles/${firstChar}/${encodeURIComponent(clean)}.json`
            ];
            for (let url of urls) {
                try {
                    let resp = await fetch(url);
                    if (resp.ok) {
                        let data = await resp.json();
                        if (data && data.d && data.d.length > 0) {
                            let candidates = [];
                            for (let item of data.d) {
                                if (item.i && item.i.imageUrl) {
                                    let matchScore = 0;
                                    if (item.l && item.l.toLowerCase() === cleanTitle.toLowerCase()) matchScore += 2;
                                    if (year && item.y && String(item.y) === String(year)) matchScore += 2;
                                    if (movieId && item.id === movieId) matchScore += 4;
                                    candidates.push({ item, score: matchScore });
                                }
                            }
                            candidates.sort((a, b) => b.score - a.score);
                            for (let cand of candidates) {
                                let verified = await testImageUrl(cand.item.i.imageUrl);
                                if (verified) return verified;
                            }
                        }
                    }
                } catch (e) {}
            }
        }
    } catch (e) {
        console.debug("IMDb suggestion lookup error:", e);
    }

    // 2. Try OMDb API with movie ID (tt...) if it's an IMDb id
    if (movieId && movieId.startsWith("tt")) {
        for (let key of OMDB_API_KEYS) {
            try {
                let resp = await fetch(`https://www.omdbapi.com/?i=${encodeURIComponent(movieId)}&apikey=${key}`);
                if (resp.ok) {
                    let data = await resp.json();
                    if (data && data.Response === "True" && data.Poster && data.Poster !== "N/A") {
                        let verified = await testImageUrl(data.Poster);
                        if (verified) return verified;
                    }
                }
            } catch (e) {
                console.debug("OMDb id lookup error:", e);
            }
        }
    }

    // 3. Try OMDb API by title & year
    for (let key of OMDB_API_KEYS) {
        try {
            let queryUrl = `https://www.omdbapi.com/?t=${encodeURIComponent(cleanTitle)}${year ? '&y=' + year : ''}&apikey=${key}`;
            let resp = await fetch(queryUrl);
            if (resp.ok) {
                let data = await resp.json();
                if (data && data.Response === "True" && data.Poster && data.Poster !== "N/A") {
                    let verified = await testImageUrl(data.Poster);
                    if (verified) return verified;
                }
            }
        } catch (e) {
            console.debug("OMDb title lookup error:", e);
        }
    }

    // 4. Try MediaWiki Action Search API (CORS-enabled via origin=*)
    try {
        let searchEndpoint = `https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=${encodeURIComponent(cleanTitle + " film")}&gsrlimit=1&prop=pageimages&format=json&pithumbsize=600&origin=*`;
        let resp = await fetch(searchEndpoint);
        if (resp.ok) {
            let data = await resp.json();
            let pages = data.query && data.query.pages;
            if (pages) {
                for (let pageId in pages) {
                    if (pages[pageId].thumbnail && pages[pageId].thumbnail.source) {
                        let verified = await testImageUrl(pages[pageId].thumbnail.source);
                        if (verified) return verified;
                    }
                }
            }
        }
    } catch (e) {
        console.debug("MediaWiki search error:", e);
    }

    return null;
}

/**
 * Loads movie cover image asynchronously with genre-based placeholder and overlay.
 * @param {string} movieId
 * @param {string} title
 * @param {string|number} year
 * @param {string} genres
 */
async function loadMoviePoster(movieId, title, year, genres) {
    let posterImg = document.getElementById("movie_poster");
    let caption = document.getElementById("poster_caption");
    let overlay = document.getElementById("poster_overlay");
    let badge = document.getElementById("poster_genre_badge");
    let overlayTitle = document.getElementById("poster_overlay_title");
    let overlayYear = document.getElementById("poster_overlay_year");

    if (caption && title) {
        caption.innerText = title;
    }

    let primaryGenre = "Movie";
    if (genres) {
        let list = genres.split(', ').filter(Boolean);
        if (list.length > 0) primaryGenre = list[0].trim();
    }

    if (badge) badge.innerText = primaryGenre;
    if (overlayTitle) overlayTitle.innerText = title || "";
    if (overlayYear) overlayYear.innerText = year ? `(${year})` : "";

    // Set initial genre-based cinema image immediately with overlay
    let fallbackImage = getGenrePlaceholder(genres);
    if (posterImg) {
        posterImg.onerror = function() {
            this.onerror = null;
            this.src = fallbackImage;
            if (overlay) overlay.style.display = "flex";
        };
        posterImg.src = fallbackImage;
        if (overlay) overlay.style.display = "flex";
    }

    if (!title || !title.trim()) return;

    let foundUrl = await fetchMoviePoster(movieId, title, year);
    if (foundUrl && posterImg) {
        let verified = await testImageUrl(foundUrl);
        if (verified) {
            posterImg.src = verified;
            if (overlay) overlay.style.display = "none";
            return;
        }
    }

    // If no verified poster found, keep fallback image and show overlay
    if (posterImg) {
        posterImg.src = fallbackImage;
    }
    if (overlay) {
        overlay.style.display = "flex";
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

    if (!resultData || resultData.length === 0) {
        movieTableBodyElement.append('<tr><td colspan="8" class="text-center text-muted">No movie details found.</td></tr>');
        let caption = document.getElementById("poster_caption");
        if (caption) caption.innerText = "Movie not found";
        return;
    }

    let movie = resultData[0];

    // Update page heading
    if (movie["movie_title"]) {
        jQuery("#movie_page_title").text(movie["movie_title"]);
    }

    // Trigger asynchronous poster lookup
    loadMoviePoster(Id, movie["movie_title"], movie["movie_year"], movie["genre"]);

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
