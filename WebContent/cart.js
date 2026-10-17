/**
 * Handles fetching and displaying the cart items on the shopping cart page
 */

function handleCartResult(resultData) {
    console.log("handleCartResult: populating cart items");
    console.log(resultData);

    let cartTableBodyElement = jQuery("#cart_table_body");
    cartTableBodyElement.empty(); // Clear existing rows

    let items = resultData["items"];
    let totalItems = resultData["totalItems"];

    // Populate total items count if element exists
    jQuery("#total_items_count").text(totalItems);

    let rowHTML = "";
    if (items.length === 0) {
        rowHTML += "<tr><td colspan='2' class='text-center'>Your cart is empty</td></tr>";
    } else {
        for (let i = 0; i < items.length; i++) {
            rowHTML += "<tr>";
            rowHTML += "<td>" + items[i].quantity + "</td>";
            rowHTML += "<td>" + items[i].title + "</td>";
            rowHTML += "</tr>";
        }
    }
    cartTableBodyElement.append(rowHTML);
}

// Fetch cart items when the page loads
jQuery(document).ready(() => {
    jQuery.ajax({
        dataType: "json",
        method: "GET",
        url: "api/cart",
        success: (resultData) => handleCartResult(resultData),
        error: (jqXHR, textStatus, errorThrown) => {
            console.error("Error fetching cart data:", textStatus, errorThrown);
        }
    });
});