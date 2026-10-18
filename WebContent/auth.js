function handleAuthResult(resultData) {
    if (resultData["require_auth"] === true) {
        alert("You must be authenticated to access this site");
        window.location.href = "login.html";
    }
}

jQuery.ajax({
    header: "Cache-Control: no-cache",
    cache: false,
    dataType: "json",
    method: "GET",
    url: "api/auth/status",
    success: (resultData) => handleAuthResult(resultData),
    error: (xhr, status, error) => {
        // For debugging cause website is so slow D:
        console.error("Auth check failed status:", xhr.status, error);
    }
});