(function () {
    var notificationCounter = 0;
    var fields = ['firstName', 'lastName', 'street', 'postalCode', 'city', 'country'];

    function escapeHtml(text) {
        var div = document.createElement('div');
        div.textContent = text == null ? '' : String(text);
        return div.innerHTML;
    }

    function showNotification(type, message, fieldErrors) {
        notificationCounter++;
        var html = '<div class="notification ' + type + '" role="alert" data-notification-id="' + notificationCounter + '">';
        if (type === 'error') {
            html += '<div class="error-message">' + escapeHtml(message) + '</div>';
            (fieldErrors || []).forEach(function (err) {
                var fieldPart = err.field ? err.field + ': ' : '';
                html += '<div class="field-error">' + escapeHtml(fieldPart + err.message) + '</div>';
            });
        } else {
            html += escapeHtml(message);
        }
        html += '</div>';
        document.getElementById('notifications').innerHTML = html;
    }

    function input(field) {
        return document.getElementById('profile-' + field);
    }

    // The backend validates (required fields, spaces count as empty, US/DE/GB) and reports each field to correct.
    document.getElementById('profileForm').addEventListener('submit', async function (e) {
        e.preventDefault();
        var button = document.getElementById('saveProfileBtn');
        button.disabled = true;
        button.textContent = 'Saving...';
        var body = {};
        fields.forEach(function (field) { body[field] = input(field).value; });
        try {
            var response = await fetch('/api/account/profile', {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(body)
            });
            var data = await response.json();
            if (response.ok) {
                fields.forEach(function (field) { input(field).value = data[field] || ''; });
                input('email').value = data.email || '';
                showNotification('success', 'Your profile has been saved.');
            } else {
                showNotification('error', data.detail || 'Failed to save the profile', data.errors);
            }
        } catch (err) {
            showNotification('error', 'Network error: ' + err.message);
        } finally {
            button.disabled = false;
            button.textContent = 'Save profile';
        }
    });

    // The page renders the button disabled: a click before this script has loaded would submit the form natively and lose it.
    document.getElementById('saveProfileBtn').disabled = false;
})();
