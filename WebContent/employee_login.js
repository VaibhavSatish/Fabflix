let recaptcha = undefined;

function onRecaptchaSuccess(response) {
    recaptcha = response;
}

function handleLoginResult(resultData) {
    if (resultData["code"] === 0) {
        window.location.href = "index.html";
        return;
    }
    const response = jQuery("#loginResponse");
    let loginResponse = undefined;
    if (resultData["code"] === 1) {
        loginResponse = 'Incorrect Username or Password';
    }
    else if (resultData["code"] === -2) {
        loginResponse = 'Recaptcha failed! Try again later!';
    }
    else {
        loginResponse = 'Form errored out. Try again later!';
    }
    response.text(loginResponse);
}


jQuery( '#loginForm' ).submit(function( event ) {
    event.preventDefault();
    let email = jQuery( '#email' ).val();
    let password = jQuery('#password').val();
    console.log(recaptcha);
    jQuery.ajax({
        type: 'POST',
        url: 'api/fabflix/_dashboard',
        contentType: 'application/json',
        data: JSON.stringify({"email": email, "password": password, "recaptcha": recaptcha}),
        dataType: 'json',
        success: (resultData) => handleLoginResult(resultData),
        error: () => {
            jQuery("#loginResponse").text('Connection error. Try again later!');
            grecaptcha.reset();
            recaptcha = undefined;
        }
    });
    grecaptcha.reset();
    recaptcha = undefined;


});
