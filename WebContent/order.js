/**
 * Reads the order snapshot saved by payment.js into sessionStorage
 * and renders the order summary table on order.html.
 */
jQuery(document).ready(function () {
    const rawItems     = sessionStorage.getItem("lastOrderItems");
    const totalItems   = sessionStorage.getItem("lastOrderTotalItems");
    const totalCount   = sessionStorage.getItem("lastOrderTotalCount");
    const totalPrice   = sessionStorage.getItem("lastOrderTotalPrice");

    // Clear the data so a page-refresh shows an empty state rather than stale data
    sessionStorage.removeItem("lastOrderItems");
    sessionStorage.removeItem("lastOrderTotalItems");
    sessionStorage.removeItem("lastOrderTotalCount");
    sessionStorage.removeItem("lastOrderTotalPrice");

    let items = [];
    try {
        items = rawItems ? JSON.parse(rawItems) : [];
    } catch (e) {
        console.error("Could not parse order items:", e);
    }

    const tbody = jQuery("#order_table_body");
    tbody.empty();

    if (!items || items.length === 0) {
        tbody.append("<tr><td colspan='3' class='text-center text-muted'>No order data available.</td></tr>");
    } else {
        items.forEach(function (item) {
            const row = `<tr>
                <td>${item.title}</td>
                <td>${item.quantity}</td>
                <td>$${Number(item.price).toFixed(2)}</td>
            </tr>`;
            tbody.append(row);
        });
    }

    // Populate summary stats
    jQuery("#order_total_movies").text(totalItems || 0);
    jQuery("#order_total_items").text(totalCount  || 0);
    jQuery("#order_total_price").text(totalPrice ? `$${totalPrice}` : "$0.00");
});
