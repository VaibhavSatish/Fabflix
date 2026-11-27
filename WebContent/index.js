/**
 * This example is following frontend and backend separation.
 *
 * Before this .js is loaded, the HTML skeleton is created.
 *
 * This .js performs two steps:
 *      1. Use jQuery to talk to backend API to get the JSON data.
 *      2. Populate the data to correct HTML elements.
 */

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
                            // Find the best match by title and year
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

    // 2. Try OMDb API with movie ID (tt...) if available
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
 * Loads movie poster asynchronously into an <img> element by id,
 * upgrading to the official poster once fetched and verified.
 */
async function loadIndexPoster(movieId, title, year, index, placeholderImg) {
    let imgEl = document.getElementById(`movie_poster_${index}`);
    let overlayEl = document.getElementById(`poster_overlay_${index}`);
    if (!imgEl || !title) return;

    // Attach foolproof error recovery on the image element
    imgEl.onerror = function() {
        this.onerror = null;
        this.src = placeholderImg;
        if (overlayEl) overlayEl.style.display = "flex";
    };

    let foundUrl = await fetchMoviePoster(movieId, title, year);
    if (foundUrl && imgEl) {
        let verified = await testImageUrl(foundUrl);
        if (verified) {
            imgEl.src = verified;
            if (overlayEl) {
                overlayEl.style.display = "none";
            }
            return;
        }
    }

    // Fallback: keep placeholder and ensure overlay is visible
    imgEl.src = placeholderImg;
    if (overlayEl) {
        overlayEl.style.display = "flex";
    }
}

const STARTING_TITLES = ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9',
    'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'I', 'J', 'K', 'L', 'M', 'N', 'O', 'P', 'Q',
    'R', 'S', 'T', 'U', 'V', 'W', 'X', 'Y', 'Z'
];

function handleIndexResult(resultData) {
    console.log("handleIndexResult: populating movies table from resultData");

    // Populate the movie titles
    let titleList = "#title_list";
    let titleListElement = jQuery(titleList);
    titleListElement.empty();
    let titleListHTML = "";
    for (const startingTitle of STARTING_TITLES) {
        titleListHTML += '<div class="col">' + '<a href="movies.html?starting=' + startingTitle + '&page=1" class="text-decoration-none fw-semibold">' + startingTitle + '</a> ' + '</div>';
    }
    titleListElement.append(titleListHTML);

    if (!resultData || resultData.length === 0) {
        return;
    }

    // Iterate through resultData, no more than 6 entries
    for (let i = 0; i < Math.min(6, resultData.length); i++) {
        let iconBodyElement = jQuery(`#icon${i}`);
        let cardTextElement = jQuery(`#details${i}`);
        let viewButtonElement = jQuery(`#view${i}`);
        let ratingTextElement = jQuery(`#rating${i}`);

        iconBodyElement.empty();
        cardTextElement.empty();
        viewButtonElement.empty();
        ratingTextElement.empty();

        let movie = resultData[i];
        let title = movie["movie_title"] || "Untitled";
        let year = movie["movie_year"] || "";
        let rating = movie["movie_rating"] !== null && movie["movie_rating"] !== undefined ? movie["movie_rating"] : "N/A";
        let placeholderImg = getGenrePlaceholder(movie["movie_genres"]);
        let genresStr = movie["movie_genres"] ? movie["movie_genres"].split(', ').filter(Boolean).join(', ') : 'N/A';
        let primaryGenre = genresStr !== 'N/A' ? genresStr.split(',')[0].trim() : 'Movie';

        // Poster image wrapper with a real cinematic genre image placeholder and poster-styled overlay
        let iconRowHTML = `
            <div class="position-relative overflow-hidden bg-dark text-center" style="height: 230px;">
                <img id="movie_poster_${i}" src="${placeholderImg}" alt="${title}" class="w-100 h-100" referrerpolicy="no-referrer" style="object-fit: cover;" />
                <div id="poster_overlay_${i}" class="position-absolute top-0 start-0 w-100 h-100 d-flex flex-column justify-content-between p-3 text-start"
                     style="background: linear-gradient(180deg, rgba(0,0,0,0.6) 0%, rgba(0,0,0,0.1) 40%, rgba(0,0,0,0.85) 100%); pointer-events: none;">
                    <div>
                        <span class="badge bg-danger text-uppercase fw-bold shadow-sm" style="font-size: 0.65rem; letter-spacing: 1px;">
                            ${primaryGenre}
                        </span>
                    </div>
                    <div>
                        <h6 class="fw-bold text-white mb-0 text-truncate" style="text-shadow: 0 2px 4px rgba(0,0,0,0.9); font-size: 0.95rem;">${title}</h6>
                        <small class="text-white-50" style="font-size: 0.75rem;">${year}</small>
                    </div>
                </div>
            </div>
        `;

        // Card details: Title, Year, Genres, Stars
        let starsStr = movie["movie_stars"] ? movie["movie_stars"].split(', ').filter(Boolean).join(', ') : 'N/A';

        let cardRowHTML = `
            <h6 class="fw-bold mb-1 text-truncate" title="${title}">${title}</h6>
            <small class="text-muted d-block mb-2">${year}</small>
            <div class="small text-secondary mb-1 text-truncate"><strong>Genres:</strong> ${genresStr}</div>
            <div class="small text-secondary text-truncate"><strong>Stars:</strong> ${starsStr}</div>
        `;

        let viewRowHTML = `<button type="button" class="btn btn-sm btn-outline-primary px-3" onclick="window.location.href='single-movie.html?id=${movie['movie_id']}';">View</button>`;

        let ratingRowHTML = `
            <svg xmlns="http://www.w3.org/2000/svg" width="18" height="18" viewBox="0 0 24 24" fill="currentColor" class="text-warning me-1" style="vertical-align: -3px;">
                <path d="M12 2l3.09 6.26L22 9.27l-5 4.87 1.18 6.88L12 17.77l-6.18 3.25L7 14.14 2 9.27l6.91-1.01L12 2z"/>
            </svg>
            <span class="fw-semibold">${rating}</span>
        `;

        iconBodyElement.append(iconRowHTML);
        cardTextElement.append(cardRowHTML);
        viewButtonElement.append(viewRowHTML);
        ratingTextElement.append(ratingRowHTML);

        loadIndexPoster(movie["movie_id"], title, year, i, placeholderImg);
    }
}

function handleTitleLookupSuccess(resultData, query, doneCallback) {
    const suggestions = [];
    for (let i = 0; (i < 10) && (i < resultData.length); i++) {
        suggestions.push({
            value: resultData[i]["movie_title"],
            data: resultData[i]["movie_id"]
        });
    }
    doneCallback({suggestions: suggestions});
}

function handleTitleLookup(query, doneCallback) {
    console.log("autocomplete initiated");
    console.log("sending AJAX request to backend Java Servlet");
    const result = localStorage.getItem(query)
    if (result === null) {
        jQuery.ajax({
            dataType: "json",
            method: "GET",
            url: "api/movies?title=" + encodeURI(query),
            success: (resultData) => {
                localStorage.setItem(query, JSON.stringify(resultData));
                if (resultData !== undefined) {
                    handleTitleLookupSuccess(resultData, query, doneCallback);
                }
            },
            error: (errorData) => {
                console.log("lookup error");
                console.log(errorData);
            }
        });
    }
    else {
        console.log("result is cached");
        handleTitleLookupSuccess(JSON.parse(result), query, doneCallback);
    }

}

function handleTitleSelectSuggestion(suggestion) {
    console.log("insert title select suggestion here");
    console.log("suggestion: " + suggestion.data);

    window.location.href = "single-movie.html?id=" + encodeURI(suggestion.data);
}

/**
 * Autocomplete for title, year, director, and star done by JQuery
 */
$('#autocomplete-title').autocomplete({
    lookup: (query, doneCallback) => {
        handleTitleLookup(query, doneCallback)
    },
    onSelect: (suggestion) => {
        handleTitleSelectSuggestion(suggestion);
    },
    minChars: 3
});
// $('#autocomplete-year')
// $('#autocomplete-director')
// $('#autocomplete-star')

/**
 * Once this .js is loaded, following scripts will be executed by the browser
 */
jQuery.ajax({
    dataType: "json",
    method: "GET",
    url: "api/movies",
    success: (resultData) => handleIndexResult(resultData)
});
