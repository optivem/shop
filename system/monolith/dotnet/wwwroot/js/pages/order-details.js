async function loadOrderDetails() {
    var orderNumber = document.querySelector('[data-order-number]').dataset.orderNumber;
    var loading = document.getElementById('loading');
    var orderDetails = document.getElementById('orderDetails');
    var notFound = document.getElementById('notFound');
    var errorMessage = document.getElementById('errorMessage');

    if (!orderNumber) {
        loading.style.display = 'none';
        notFound.style.display = 'block';
        return;
    }

    try {
        var response = await fetch('/api/orders/' + encodeURIComponent(orderNumber));

        loading.style.display = 'none';

        if (response.status === 404) {
            notFound.style.display = 'block';
            return;
        }

        if (!response.ok) {
            var data = await response.json();
            errorMessage.innerHTML = '<div class="alert alert-danger d-flex justify-content-between align-items-center" role="alert"><div><strong>Error:</strong> ' + (data.detail || 'Failed to load order') + '</div></div>';
            errorMessage.style.display = 'block';
            return;
        }

        var order = await response.json();

        document.getElementById('detailOrderNumber').textContent = order.orderNumber;
        document.getElementById('detailOrderTimestamp').textContent = new Date(order.orderTimestamp).toLocaleString('en-US', { timeZone: 'UTC' });

        var statusEl = document.getElementById('detailStatus');
        statusEl.className = 'order-status status-' + order.status;
        statusEl.textContent = order.status;

        document.getElementById('detailSku').textContent = order.sku;
        document.getElementById('detailQuantity').textContent = order.quantity;
        document.getElementById('detailCountry').textContent = order.country;
        var address = order.shippingAddress;
        if (address) {
            document.getElementById('detailShippingAddress').textContent = address.firstName + ' ' + address.lastName + ', '
                + address.street + ', ' + address.postalCode + ' ' + address.city + ', ' + address.country;
            document.getElementById('detailShippingAddressBlock').classList.remove('is-hidden');
        }
        document.getElementById('detailUnitPrice').textContent = '$' + order.unitPrice;
        document.getElementById('detailBasePrice').textContent = '$' + order.basePrice;
        document.getElementById('detailDiscountRate').textContent = (Number(order.discountRate) * 100).toFixed(2) + '%';
        document.getElementById('detailDiscountAmount').textContent = '$' + order.discountAmount;
        document.getElementById('detailSubtotalPrice').textContent = '$' + order.subtotalPrice;
        document.getElementById('detailTaxRate').textContent = (Number(order.taxRate) * 100).toFixed(2) + '%';
        document.getElementById('detailTaxAmount').textContent = '$' + order.taxAmount;
        document.getElementById('detailTotalPrice').textContent = '$' + order.totalPrice;
        document.getElementById('detailAppliedCouponCode').textContent = order.appliedCouponCode || 'None';

        var isTerminal = order.status === 'CANCELLED' || order.status === 'DELIVERED';
        if (isTerminal) {
            document.getElementById('cancelOrderBtn').remove();
            document.getElementById('deliverOrderBtn')?.remove();
        }

        orderDetails.classList.remove('is-hidden');
    } catch (err) {
        loading.style.display = 'none';
        errorMessage.innerHTML = '<div class="alert alert-danger d-flex justify-content-between align-items-center" role="alert"><div><strong>Error:</strong> Network error: ' + err.message + '</div></div>';
        errorMessage.style.display = 'block';
    }
}

async function cancelOrder() {
    var orderNumber = document.querySelector('[data-order-number]').dataset.orderNumber;
    if (!orderNumber) return;

    var notifications = document.getElementById('notifications');
    var btn = document.getElementById('cancelOrderBtn');

    window._notificationCounter = (window._notificationCounter || 0) + 1;
    var nid = window._notificationCounter;

    btn.disabled = true;
    btn.textContent = 'Cancelling...';
    notifications.innerHTML = '';

    try {
        var response = await fetch('/api/orders/' + encodeURIComponent(orderNumber) + '/cancel', { method: 'POST' });

        if (response.ok) {
            notifications.innerHTML = '<div class="notification success" role="alert" data-notification-id="' + nid + '">Order has been cancelled successfully</div>';
            void loadOrderDetails();
        } else {
            var data = await response.json();
            var errorHtml = '<div class="notification error" role="alert" data-notification-id="' + nid + '">';
            errorHtml += '<div class="error-message">' + (data.detail || 'An error occurred') + '</div>';
            if (data.errors && data.errors.length > 0) {
                data.errors.forEach(function(err) {
                    var fieldPart = err.field ? err.field + ': ' : '';
                    errorHtml += '<div class="field-error">' + fieldPart + err.message + '</div>';
                });
            }
            errorHtml += '</div>';
            notifications.innerHTML = errorHtml;
        }
    } catch (err) {
        notifications.innerHTML = '<div class="notification error" role="alert" data-notification-id="' + nid + '"><div class="error-message">Network error: ' + err.message + '</div></div>';
    } finally {
        btn.disabled = false;
        btn.textContent = 'Cancel Order';
    }
}

async function deliverOrder() {
    var orderNumber = document.querySelector('[data-order-number]').dataset.orderNumber;
    if (!orderNumber) return;

    var notifications = document.getElementById('notifications');
    var btn = document.getElementById('deliverOrderBtn');

    window._notificationCounter = (window._notificationCounter || 0) + 1;
    var nid = window._notificationCounter;

    btn.disabled = true;
    btn.textContent = 'Delivering...';
    notifications.innerHTML = '';

    try {
        var response = await fetch('/api/orders/' + encodeURIComponent(orderNumber) + '/deliver', { method: 'POST' });

        if (response.ok) {
            notifications.innerHTML = '<div class="notification success" role="alert" data-notification-id="' + nid + '">Order has been delivered successfully</div>';
            void loadOrderDetails();
        } else {
            var data = await response.json();
            var errorHtml = '<div class="notification error" role="alert" data-notification-id="' + nid + '">';
            errorHtml += '<div class="error-message">' + (data.detail || 'An error occurred') + '</div>';
            if (data.errors && data.errors.length > 0) {
                data.errors.forEach(function(err) {
                    var fieldPart = err.field ? err.field + ': ' : '';
                    errorHtml += '<div class="field-error">' + fieldPart + err.message + '</div>';
                });
            }
            errorHtml += '</div>';
            notifications.innerHTML = errorHtml;
        }
    } catch (err) {
        notifications.innerHTML = '<div class="notification error" role="alert" data-notification-id="' + nid + '"><div class="error-message">Network error: ' + err.message + '</div></div>';
    } finally {
        btn.disabled = false;
        btn.textContent = 'Deliver Order';
    }
}

document.getElementById('cancelOrderBtn').addEventListener('click', function () { void cancelOrder(); });
document.getElementById('deliverOrderBtn')?.addEventListener('click', function () { void deliverOrder(); });

await loadOrderDetails();
