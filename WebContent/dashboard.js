function setResponse(selector, message, success) {
    const element = jQuery(selector);
    element.text(message || "");
    element.toggleClass("text-success", Boolean(success));
    element.toggleClass("text-danger", !success && Boolean(message));
}

function handleStarResult(resultData) {
    setResponse("#starResponse", resultData["message"], resultData["code"] === 0);
}

function handleMovieResult(resultData) {
    setResponse("#movieResponse", resultData["message"], resultData["code"] === 0);
}

// function renderMetadata(resultData) {
//     const container = jQuery("#metadataContainer");
//     container.empty();
//     const tables = resultData["tables"] || [];
//     if (tables.length === 0) {
//         container.text("No tables found.");
//         return;
//     }

//     tables.forEach((table) => {
//         let html = "<h3 class='h5 mt-3'>" + table["name"] + "</h3>";
//         html += "<table class='table table-sm table-striped'><thead><tr><th>Attribute</th><th>Type</th></tr></thead><tbody>";
//         (table["columns"] || []).forEach((column) => {
//             html += "<tr><td>" + column["name"] + "</td><td>" + column["type"] + "</td></tr>";
//         });
//         html += "</tbody></table>";
//         container.append(html);
//     });
// }

jQuery("#addStarForm").submit(function (event) {
    event.preventDefault();
    const $form = jQuery(this);
    jQuery.ajax({
        type: "POST",
        url: "api/dashboard/star",
        contentType: "application/json",
        dataType: "json",
        data: JSON.stringify({
            name: jQuery("#starName").val(),
            birthYear: jQuery("#starBirthYear").val()
        }),
        success: function(response) {
            handleStarResult(response);
            $form[0].reset();
        },
        error: () => setResponse("#starResponse", "Failed to add star.", false)
    });
});

jQuery("#addMovieForm").submit(function (event) {
    event.preventDefault();
    const $form = jQuery(this);
    jQuery.ajax({
        type: "POST",
        url: "api/dashboard/movie",
        contentType: "application/json",
        dataType: "json",
        data: JSON.stringify({
            title: jQuery("#movieTitle").val(),
            year: jQuery("#movieYear").val(),
            director: jQuery("#movieDirector").val(),
            starName: jQuery("#movieStarName").val(),
            genreName: jQuery("#movieGenreName").val(),
            rating: jQuery("#movieRating").val()
        }),
        success: function(response) {
            handleMovieResult(response);
            $form[0].reset();
        },
        error: () => setResponse("#movieResponse", "Failed to add movie. Make sure stored-procedure.sql has been run.", false)
    });
});

// jQuery.ajax({
//     type: "GET",
//     url: "api/dashboard/metadata",
//     dataType: "json",
//     success: renderMetadata,
//     error: () => jQuery("#metadataError").text("Failed to load metadata.")
// });
