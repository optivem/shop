document.getElementById('placeOrderForm').addEventListener('submit', async function(e) {
    e.preventDefault();

    const submitBtn = document.getElementById('submitBtn');
    const notifications = document.getElementById('notifications');
    const sku = document.getElementById('sku').value;
    const quantityValue = document.getElementById('quantity').value;
    const country = document.getElementById('country').value;
    const couponCode = document.getElementById('couponCode').value;

    if (!window._notificationCounter) window._notificationCounter = 0;
    window._notificationCounter++;
    var nid = window._notificationCounter;

    submitBtn.disabled = true;
    submitBtn.textContent = 'Placing Order...';
    notifications.innerHTML = '';

    try {
        const body = {};
        if (sku !== '') body.sku = sku;
        if (quantityValue !== '') {
            const trimmed = quantityValue.trim();
            if (trimmed === '') {
                body.quantity = quantityValue;
            } else {
                const num = Number(trimmed);
                body.quantity = isNaN(num) ? quantityValue : num;
            }
        }
        if (country !== '') body.country = country;
        if (couponCode !== '') body.couponCode = couponCode;

        const response = await fetch('/api/orders', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
        });

        const data = await response.json();

        if (response.ok) {
            notifications.innerHTML = '<div class="notification success" role="alert" data-notification-id="' + nid + '">Success! Order has been created with Order Number ' + data.orderNumber + '</div>';
        } else {
            let errorHtml = '<div class="notification error" role="alert" data-notification-id="' + nid + '">';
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
        submitBtn.disabled = false;
        submitBtn.textContent = 'Place Order';
    }
});
