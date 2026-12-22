// The buttons this user is served. Each status shows its own; the others are not in the page at all (drivers count them).
var actionBar = document.querySelector('.order-detail-actions');
var buttons = {
    cancel: document.getElementById('cancelOrderBtn'),
    ship: document.getElementById('shipOrderBtn'),
    deliver: document.getElementById('deliverOrderBtn'),
    track: document.getElementById('trackOrderBtn')
};

function showActions(status) {
    var offered = [];
    if (status === 'PLACED') offered = [buttons.cancel, buttons.ship, buttons.deliver];
    if (status === 'SHIPPED') offered = [buttons.track];
    actionBar.replaceChildren(...offered.filter(Boolean));
}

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

        if (order.trackingNumber) {
            document.getElementById('detailTrackingNumber').textContent = order.trackingNumber;
            document.getElementById('detailTrackingNumberBlock').classList.remove('is-hidden');
        }

        showActions(order.status);

        orderDetails.classList.remove('is-hidden');
    } catch (err) {
        loading.style.display = 'none';
        errorMessage.innerHTML = '<div class="alert alert-danger d-flex justify-content-between align-items-center" role="alert"><div><strong>Error:</strong> Network error: ' + err.message + '</div></div>';
        errorMessage.style.display = 'block';
    }
}

// Calls one of the order's actions and shows what came of it.
async function runAction(btn, url, method, busyText, onSuccess) {
    var orderNumber = document.querySelector('[data-order-number]').dataset.orderNumber;
    if (!orderNumber) return;

    var notifications = document.getElementById('notifications');
    var idleText = btn.textContent;

    window._notificationCounter = (window._notificationCounter || 0) + 1;
    var nid = window._notificationCounter;

    btn.disabled = true;
    btn.textContent = busyText;
    notifications.innerHTML = '';

    try {
        var response = await fetch('/api/orders/' + encodeURIComponent(orderNumber) + '/' + url, { method: method });

        if (response.ok) {
            await onSuccess(response, nid);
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
        btn.textContent = idleText;
    }
}

function succeeded(message) {
    return function(response, nid) {
        document.getElementById('notifications').innerHTML = '<div class="notification success" role="alert" data-notification-id="' + nid + '">' + message + '</div>';
        return loadOrderDetails();
    };
}

// Track Order (UC-015): the carrier's report of the delivery moves the order to DELIVERED, so reload it then.
async function showShipmentStatus(response) {
    var tracking = await response.json();
    document.getElementById('detailShipmentStatus').textContent = tracking.status;
    document.getElementById('detailShipmentStatusBlock').classList.remove('is-hidden');
    if (tracking.status === 'DELIVERED') await loadOrderDetails();
}

buttons.cancel.addEventListener('click', function () { void runAction(buttons.cancel, 'cancel', 'POST', 'Cancelling...', succeeded('Order has been cancelled successfully')); });
buttons.ship?.addEventListener('click', function () { void runAction(buttons.ship, 'ship', 'POST', 'Shipping...', succeeded('Order has been shipped successfully')); });
buttons.deliver?.addEventListener('click', function () { void runAction(buttons.deliver, 'deliver', 'POST', 'Delivering...', succeeded('Order has been delivered successfully')); });
buttons.track.addEventListener('click', function () { void runAction(buttons.track, 'tracking', 'GET', 'Tracking...', showShipmentStatus); });

await loadOrderDetails();
