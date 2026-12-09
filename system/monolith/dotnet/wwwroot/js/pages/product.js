(function () {
    // The stepper moves by 1 within 1..99; a typed quantity is checked by the server when added.
    var input = document.getElementById('product-quantity');
    if (!input) return;
    document.querySelectorAll('[data-step]').forEach(function (button) {
        button.addEventListener('click', function () {
            var current = /^\d+$/.test(input.value.trim()) ? Number(input.value.trim()) : 1;
            if (current < 1 || current > 99) current = 1;
            var next = Math.min(99, Math.max(1, current + Number(button.getAttribute('data-step'))));
            input.value = String(next);
        });
    });
})();
