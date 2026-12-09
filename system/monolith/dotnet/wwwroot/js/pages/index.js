(function () {
    var form = document.getElementById('catalogQuery');
    // Filters apply as soon as they change, like the other storefronts.
    form.addEventListener('change', function () { form.submit(); });
    document.getElementById('catalog-sort').addEventListener('change', function () { form.submit(); });
    var toggle = document.getElementById('filtersToggle');
    toggle.addEventListener('click', function () {
        var open = form.classList.toggle('d-none');
        form.classList.toggle('mt-3', !open);
        toggle.setAttribute('aria-expanded', String(!open));
    });
})();
