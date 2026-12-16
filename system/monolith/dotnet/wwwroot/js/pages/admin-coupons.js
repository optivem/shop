// The Clock's time when the page rendered (ISO-8601), or null when the Clock couldn't be reached.
var clockNow = document.getElementById('couponsTable').dataset.clockNow || null;

/** Worked out as the React frontend does, but against the Clock's time rather than the browser's. */
function couponStatus(coupon) {
    var now = clockNow ? new Date(clockNow) : new Date();
    if (coupon.validFrom && now < new Date(coupon.validFrom)) return 'Not Yet Valid';
    if (coupon.validTo && now > new Date(coupon.validTo)) return 'Expired';
    if (coupon.usageLimit !== null && coupon.usageLimit !== undefined && coupon.usedCount >= coupon.usageLimit) return 'Limit Reached';
    return 'Active';
}

function statusClass(status) {
    if (status === 'Active') return 'coupon-status-active';
    if (status === 'Not Yet Valid') return 'coupon-status-scheduled';
    return 'coupon-status-inactive';
}

function formatDate(dateStr) {
    if (!dateStr) return null;
    return new Date(dateStr).toLocaleString('en-US', { timeZone: 'UTC' });
}

function formatUsageLimit(limit) {
    if (limit === null || limit === undefined || limit === 2147483647) return 'Unlimited';
    return limit.toString();
}

async function loadCoupons() {
    var loading = document.getElementById('couponsLoading');
    var tableDiv = document.getElementById('couponsTable');
    var tbody = document.getElementById('couponsBody');

    loading.style.display = 'block';
    tableDiv.style.display = 'none';

    try {
        var response = await fetch('/api/coupons');
        var data = await response.json();
        var coupons = data.coupons || [];

        loading.style.display = 'none';

        tbody.innerHTML = '';
        if (coupons.length === 0) {
            tbody.innerHTML = '<tr><td colspan="7" class="text-center text-muted py-3">No coupons found</td></tr>';
        }
        coupons.forEach(function(c) {
            var row = document.createElement('tr');
            row.innerHTML =
                '<td>' + c.code + '</td>' +
                '<td>' + (Number(c.discountRate) * 100).toFixed(0) + '%</td>' +
                '<td>' + (c.validFrom ? formatDate(c.validFrom) : 'Immediate') + '</td>' +
                '<td>' + (c.validTo ? formatDate(c.validTo) : 'Never') + '</td>' +
                '<td>' + formatUsageLimit(c.usageLimit) + '</td>' +
                '<td>' + c.usedCount + '</td>' +
                '<td><span class="badge coupon-status ' + statusClass(couponStatus(c)) + '">' + couponStatus(c) + '</span></td>';
            tbody.appendChild(row);
        });

        tableDiv.style.display = 'block';
    } catch (err) {
        loading.style.display = 'none';
        alert('Failed to load coupons: ' + err.message);
    }
}

var notificationCounter = 0;

function showNotification(type, message, fields) {
    notificationCounter++;
    var nid = notificationCounter;
    var notifications = document.getElementById('notifications');
    var html = '<div class="notification ' + type + '" role="alert" data-notification-id="' + nid + '">';
    if (type === 'error') {
        html += '<div class="error-message">' + message + '</div>';
        if (fields && fields.length > 0) {
            fields.forEach(function(err) {
                var fieldPart = err.field ? err.field + ': ' : '';
                html += '<div class="field-error">' + fieldPart + err.message + '</div>';
            });
        }
    } else {
        html += message;
    }
    html += '</div>';
    notifications.innerHTML = html;
}

async function createCoupon(event) {
    event.preventDefault();

    var body = {
        code: document.getElementById('couponCode').value,
        discountRate: document.getElementById('discountRate').value || null
    };

    var validFrom = document.getElementById('validFrom').value;
    if (validFrom) body.validFrom = new Date(validFrom + 'Z').toISOString();

    var validTo = document.getElementById('validTo').value;
    if (validTo) body.validTo = new Date(validTo + 'Z').toISOString();

    var usageLimit = document.getElementById('usageLimit').value;
    if (usageLimit) body.usageLimit = Number.parseInt(usageLimit, 10);

    try {
        var response = await fetch('/api/coupons', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
        });

        if (response.ok) {
            showNotification('success', "Coupon '" + body.code + "' created successfully!");
            document.getElementById('createCouponForm').reset();
            setTimeout(loadCoupons, 100);
        } else {
            var data = await response.json();
            showNotification('error', data.detail || 'Failed to create coupon', data.errors);
        }
    } catch (err) {
        showNotification('error', 'Network error: ' + err.message);
    }
}

document.getElementById('createCouponForm').addEventListener('submit', createCoupon);
// The page renders the button disabled: a click before this script has loaded would submit the form natively and lose it.
document.querySelector('.coupon-submit').disabled = false;
document.querySelector('.coupon-refresh').addEventListener('click', function () { void loadCoupons(); });

await loadCoupons();
