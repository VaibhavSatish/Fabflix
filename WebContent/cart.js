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
    let total_count = 0;
    let price = 6.99;

    // Populate total items count if element exists

    let rowHTML = "";
    if (items.length === 0) {
        rowHTML += "<tr><td colspan='2' class='text-center'>Your cart is empty</td></tr>";
    } else {
        for (let i = 0; i < items.length; i++) {
            rowHTML += "<tr>";
            total_count += items[i].quantity;
            rowHTML += `<td>
                <button class="btn btn-sm btn-outline-danger me-1" onclick="updateQuantity('${items[i].title}', 'decrease')">-</button>
                <span class="px-2">${items[i].quantity}</span>
                <button class="btn btn-sm btn-outline-success ms-1" onclick="updateQuantity('${items[i].title}', 'increase')">+</button>
            </td>`;
            rowHTML += "<td>" + items[i].title + "</td>";
            rowHTML += "<td>" + price + "$" + "</td>";
            rowHTML += `<td><button class="btn btn-sm btn-outline-danger" onClick="updateQuantity('${items[i].title}', 'delete')">`;
            rowHTML += `    <img src="images/trash.png" alt="Delete" style="width: 16px; height: 16px; vertical-align: middle;">`;
            rowHTML += `  </button></td>`;
            rowHTML += "</tr>";
        }
    }

    cartTableBodyElement.append(rowHTML);
    jQuery("#total_movies_count").text(`Total Number of Unique Movies: ${totalItems}`);
    jQuery("#total_items_count").text(`Total Number of Items: ${total_count}`);
    jQuery("#total_price").text(`Total: ${(total_count * price).toFixed(2)}$`);
}

function updateQuantity(itemTitle, action) {
    jQuery.ajax({
        dataType: "json",
        method: "GET",
        url: "api/cart",
        data: {
            title: itemTitle,
            action: action // Sends "increase" or "decrease"
        },
        success: (resultData) => handleCartResult(resultData),
        error: (jqXHR, textStatus, errorThrown) => {
            if (jqXHR.status === 401) {
                window.location.href = "login.html";
                return;
            }
            console.error("Error updating cart quantity:", textStatus, errorThrown);
        }
    });
}

// Fetch cart items when the page loads
jQuery(document).ready(() => {
    jQuery.ajax({
        dataType: "json",
        method: "GET",
        url: "api/cart",
        success: (resultData) => handleCartResult(resultData),
        error: (jqXHR, textStatus, errorThrown) => {
            if (jqXHR.status === 401) {
                window.location.href = "login.html";
                return;
            }
            console.error("Error fetching cart data:", textStatus, errorThrown);
        }
    });
});