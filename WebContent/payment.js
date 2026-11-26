/**
 * Handles fetching and displaying the cart items on the shopping cart page
 */
function handleCartResult(resultData) {
    console.log("handleCartResult: populating payment items");
    console.log(resultData);

    let cartTableBodyElement = jQuery("#payment_table_body");
    cartTableBodyElement.empty(); // Clear existing rows

    let items = resultData["items"];
    let totalItems = resultData["totalItems"];
    let total_count = 0;
    let price = 6.99;

    let rowHTML = "";
    if (!items || items.length === 0) {
        rowHTML += "<tr><td colspan='3' class='text-center'>Your cart is empty</td></tr>";
    } else {
        for (let i = 0; i < items.length; i++) {
            rowHTML += "<tr>";
            total_count += items[i].quantity;
            rowHTML += "<td>" + items[i].quantity + "</td>";
            rowHTML += "<td>" + items[i].title + "</td>";
            rowHTML += "<td>" + price + "$" + "</td>";
            rowHTML += "</tr>";
        }
    }

    cartTableBodyElement.append(rowHTML);
    jQuery("#total_movies_count").text(`Total Number of Unique Movies: ${totalItems}`);
    jQuery("#total_items_count").text(`Total Number of Items: ${total_count}`);
    jQuery("#total_price").text(`Total: ${(total_count * price).toFixed(2)}$`);

    // Keep a snapshot so handlePaymentResult can persist it to sessionStorage
    window._cartSnapshot = items ? items.map(item => ({
        title: item.title,
        quantity: item.quantity,
        price: price
    })) : [];
    window._cartTotalItems  = totalItems;
    window._cartTotalCount  = total_count;
    window._cartTotalPrice  = (total_count * price).toFixed(2);
}

/**
 * Handles the response from the OrderServlet submission
 */
function handlePaymentResult(resultData) {
    console.log("handlePaymentResult:", resultData);

    if (resultData["status"] === "success") {
        // Save the last-known cart snapshot to sessionStorage so order.html can display it
        sessionStorage.setItem("lastOrderItems", JSON.stringify(window._cartSnapshot || []));
        sessionStorage.setItem("lastOrderTotalItems", window._cartTotalItems || 0);
        sessionStorage.setItem("lastOrderTotalCount", window._cartTotalCount || 0);
        sessionStorage.setItem("lastOrderTotalPrice", window._cartTotalPrice || "0.00");
        // Redirect to order success page
        window.location.href = "order.html";
    } else {
        // Display error message and remain on payments.html
        let errorMsg = resultData["message"] || resultData["errorMessage"] || "Payment processing failed.";
        jQuery("#error_message").text(errorMsg).show();
    }
}

/**
 * Handles form submission event
 */
function handlePaymentSubmit(submitEvent) {
    submitEvent.preventDefault();

    // Hide any previous error messages
    jQuery("#error_message").hide();

    jQuery.ajax({
        dataType: "json",
        method: "POST",
        url: "api/order",
        data: jQuery("#payment_processing").serialize(),
        success: (resultData) => handlePaymentResult(resultData),
        error: (jqXHR, textStatus, errorThrown) => {
            if (jqXHR.status === 401) {
                window.location.href = "login.html";
                return;
            }
            console.error("Error submitting order:", textStatus, errorThrown);
            jQuery("#error_message").text("Server error. Please try again later.").show();
        }
    });
}

// Bind handlers when DOM is ready
jQuery(document).ready(() => {
    // 1. Fetch cart summary items
    jQuery.ajax({
        dataType: "json",
        method: "GET",
        url: "api/payment",
        success: (resultData) => handleCartResult(resultData),
        error: (jqXHR, textStatus, errorThrown) => {
            if (jqXHR.status === 401) {
                window.location.href = "login.html";
                return;
            }
            console.error("Error fetching cart data:", textStatus, errorThrown);
        }
    });

    // 2. Bind submit handler to the payment form
    jQuery("#payment_processing").on("submit", (event) => handlePaymentSubmit(event));
});