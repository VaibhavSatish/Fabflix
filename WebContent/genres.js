function handleGenresResult(resultData) {
    let genreListElement = jQuery('#genre_list');
    let listElements = "";
    for (const genre of resultData) {
        listElements += '<div class="col">' + '<a href="movies.html?genre=' + genre +'&page=1">' + genre + '</a>' + '</div>';
    }
    genreListElement.append(listElements);
}


jQuery.ajax({
    dataType: "json",  // Setting return data type
    method: "GET",// Setting request method
    url: "api/genres", // Setting request url, which is mapped by SingleMovieServlet in SingleMoviePage.java
    success: (resultData) => handleGenresResult(resultData)
})
