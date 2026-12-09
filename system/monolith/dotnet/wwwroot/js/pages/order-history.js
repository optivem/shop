var isAdmin = document.getElementById('ordersTableContainer').dataset.isAdmin === 'true';
var chevronIcon = document.getElementById('chevronIcon').innerHTML;

function ordersUrl(params) {
    var query = new URLSearchParams();
    if (params.orderNumber) query.set('orderNumber', params.orderNumber);
    if (params.customer) query.set('customer', params.customer);
    var search = query.toString();
    return search ? '/api/orders?' + search : '/api/orders';
}

function selectedCustomer() {
    var select = document.getElementById('customerFilter');
    return select ? select.value : '';
}

/** Offers every customer who has placed orders, A to Z, from the admin customer list (UC-011). */
async function loadCustomers() {
    var select = document.getElementById('customerFilter');
    var customers;
    try {
        var response = await fetch('/api/admin/customers');
        if (!response.ok) return;
        customers = await response.json();
    } catch {
        // The customer filter is optional: when the list can't be loaded, the page keeps its current options.
        return;
    }
    var chosen = select.value;
    if (chosen && !customers.includes(chosen)) customers.push(chosen);
    select.innerHTML = '<option value="">All customers</option>';
    customers.forEach(function (customer) {
        var option = document.createElement('option');
        option.value = customer;
        option.textContent = customer;
        select.appendChild(option);
    });
    select.value = chosen;
}

// Only the latest reload renders: an older response that lands after a newer request is dropped.
var latestOrdersRequest = 0;

async function loadOrders() {
    var request = ++latestOrdersRequest;
    var filter = document.getElementById('orderNumberFilter').value.trim();
    var loading = document.getElementById('loading');
    var ordersTableContainer = document.getElementById('ordersTableContainer');
    var emptyMessage = document.getElementById('emptyMessage');
    var errorMessage = document.getElementById('errorMessage');
    var refreshBtn = document.getElementById('refreshBtn');

    loading.style.display = 'block';
    ordersTableContainer.style.display = 'none';
    emptyMessage.style.display = 'none';
    errorMessage.style.display = 'none';
    refreshBtn.disabled = true;

    try {
        var url = ordersUrl({ orderNumber: filter, customer: selectedCustomer() });

        var response = await fetch(url);
        var data = await response.json();
        if (request !== latestOrdersRequest) return;

        loading.style.display = 'none';
        refreshBtn.disabled = false;

        if (!response.ok) {
            errorMessage.innerHTML = '<div class="alert alert-danger d-flex flex-wrap justify-content-between align-items-center gap-2" role="alert"><div><strong>Error:</strong> ' + (data.detail || 'Failed to load orders') + '</div><button type="button" class="btn btn-outline-danger orders-retry">Try Again</button></div>';
            errorMessage.style.display = 'block';
            return;
        }

        var orders = data.orders || [];

        if (orders.length === 0) {
            emptyMessage.style.display = 'block';
            return;
        }

        var tbody = document.getElementById('ordersBody');
        tbody.innerHTML = '';

        orders.forEach(function(order) {
            var row = document.createElement('tr');
            // "View Details" stays the link's first text node: the drivers find it with contains(text(), ...).
            row.innerHTML =
                '<td class="orders-cell-orderNumber"><span class="order-number">' + order.orderNumber + '</span></td>' +
                (isAdmin ? '<td class="orders-cell-customer">' + (order.customer || '-') + '</td>' : '') +
                '<td class="orders-cell-orderTimestamp">' + new Date(order.orderTimestamp).toLocaleString('en-US', { timeZone: 'UTC' }) + '</td>' +
                '<td class="orders-cell-sku">' + order.sku + '</td>' +
                '<td class="orders-cell-quantity">' + order.quantity + '</td>' +
                '<td class="orders-cell-country">' + order.country + '</td>' +
                '<td class="orders-cell-totalPrice"><span class="order-total">$' + order.totalPrice + '</span></td>' +
                '<td class="orders-cell-appliedCouponCode">' + (order.appliedCouponCode || '-') + '</td>' +
                '<td class="orders-cell-status"><span class="order-status status-' + order.status + '">' + order.status + '</span></td>' +
                '<td class="orders-cell-actions"><a class="order-view-link" href="/order-details/' + encodeURIComponent(order.orderNumber) + '">View Details' + chevronIcon + '</a></td>';
            tbody.appendChild(row);
        });

        ordersTableContainer.style.display = 'block';
    } catch (err) {
        if (request !== latestOrdersRequest) return;
        loading.style.display = 'none';
        refreshBtn.disabled = false;
        errorMessage.innerHTML = '<div class="alert alert-danger d-flex flex-wrap justify-content-between align-items-center gap-2" role="alert"><div><strong>Error:</strong> Network error: ' + err.message + '</div><button type="button" class="btn btn-outline-danger orders-retry">Try Again</button></div>';
        errorMessage.style.display = 'block';
    }
}

document.getElementById('refreshBtn').addEventListener('click', loadOrders);
document.getElementById('errorMessage').addEventListener('click', function (e) {
    if (e.target.closest('.orders-retry')) void loadOrders();
});
document.getElementById('orderNumberFilter').addEventListener('keypress', function(e) {
    if (e.key === 'Enter') void loadOrders();
});

if (isAdmin) {
    document.getElementById('customerFilter').addEventListener('change', loadOrders);
}

await Promise.all(isAdmin ? [loadCustomers(), loadOrders()] : [loadOrders()]);
