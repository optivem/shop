(function () {
    var taxRates = JSON.parse(document.getElementById('checkoutForm').dataset.taxRates);
    var form = document.getElementById('checkoutForm');
    var addressForm = document.getElementById('addressForm');
    var saved = document.getElementById('address-saved');
    var country = document.getElementById('shipping-country');

    // The review's estimated tax follows the chosen shipping address's country (UC-009 BR-2).
    function refresh() {
        var useSaved = saved && saved.checked;
        addressForm.classList.toggle('d-none', !!useSaved);
        form.querySelectorAll('.checkout-choice').forEach(function (choice) {
            choice.classList.toggle('is-selected', choice.querySelector('input').checked);
        });
        var code = (useSaved ? saved.getAttribute('data-country') : country.value || '').trim();
        document.getElementById('taxCountry').textContent = code || '-';
        document.getElementById('taxRate').textContent = taxRates[code] || '-';
    }

    form.querySelectorAll('input[name="addressChoice"]').forEach(function (radio) {
        radio.addEventListener('change', refresh);
    });
    country.addEventListener('change', refresh);
    form.addEventListener('submit', function () {
        var button = document.getElementById('placeCheckoutOrder');
        button.disabled = true;
        button.textContent = 'Placing order...';
    });
})();
