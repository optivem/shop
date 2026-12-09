// Same-origin state-changing fetch() calls carry the CSRF token the server sets in the XSRF-TOKEN cookie.
(function () {
    var originalFetch = window.fetch;
    window.fetch = function (input, init) {
        init = init || {};
        var method = (init.method || 'GET').toUpperCase();
        if (method !== 'GET' && method !== 'HEAD') {
            var match = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/);
            if (match) {
                init.headers = new Headers(init.headers || {});
                init.headers.set('X-XSRF-TOKEN', decodeURIComponent(match[1]));
            }
        }
        return originalFetch.call(this, input, init);
    };
})();
