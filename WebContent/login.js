function handleLoginResult(resultData) {

    if (resultData["code"] === 0) {
        window.location.href = "index.html";
    }
    else if (resultData["code"] === 1) {
        const response = jQuery("#loginResponse");
        const loginResponse = 'Incorrect Username or Password';

        response.text(loginResponse);

    }
    else {
        const response = jQuery("#loginResponse");
        const loginResponse = 'Form errored out. Try again later!';

        response.text(loginResponse);

    }
}


jQuery( '#loginForm' ).submit(function( event ) {
    event.preventDefault();
    let email = jQuery( '#email' ).val();
    let password = jQuery('#password').val();
    jQuery.ajax({
        type: 'POST',
        url: 'api/login',
        contentType: 'application/json',
        data: JSON.stringify({"email": email, "password": password}),
        dataType: 'json',
        success: (resultData) => handleLoginResult(resultData)
    });
});
