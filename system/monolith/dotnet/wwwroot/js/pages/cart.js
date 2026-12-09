// A typed quantity is committed when it changes (blur) or on Enter; the server keeps the old one if it is invalid.
document.querySelectorAll('.cart-quantity').forEach(function (input) {
    input.addEventListener('change', function () {
        const form = input.form;
        if (form.requestSubmit) { form.requestSubmit(); } else { form.submit(); }
    });
});
