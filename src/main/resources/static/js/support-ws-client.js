(function (window) {
    'use strict';

    var tabAuthToken = '';

    function setTabAuthToken(token) {
        tabAuthToken = token ? String(token).trim() : '';
    }

    function getTabAuthToken() {
        return tabAuthToken;
    }

    function getContextPath() {
        var meta = document.querySelector('meta[name="app-context-path"]');
        if (!meta) return '';
        var val = meta.getAttribute('content') || '';
        if (val === '/') return '';
        return val.endsWith('/') ? val.slice(0, -1) : val;
    }

    function apiUrl(path) {
        var base = getContextPath();
        if (!path.startsWith('/')) {
            path = '/' + path;
        }
        return base + path;
    }

    function getCsrfHeaders() {
        var tokenMeta = document.querySelector('meta[name="_csrf"]');
        var headerMeta = document.querySelector('meta[name="_csrf_header"]');
        var headers = {};
        if (tokenMeta && headerMeta) {
            var token = tokenMeta.getAttribute('content');
            var header = headerMeta.getAttribute('content');
            if (token && header) {
                headers[header] = token;
            }
        }
        return headers;
    }

    function getGuestToken() {
        try {
            return window.localStorage.getItem('shop_support_guest_token') || '';
        } catch (e) {
            return '';
        }
    }

    function setGuestToken(token) {
        if (!token) return;
        try {
            window.localStorage.setItem('shop_support_guest_token', token);
        } catch (e) {
            // ignore storage errors
        }
    }

    function fetchJson(path, options) {
        var opts = Object.assign({ credentials: 'same-origin' }, options || {});
        var headers = Object.assign({ 'Accept': 'application/json' }, opts.headers || {});
        var method = (opts.method || 'GET').toUpperCase();
        if (method !== 'GET' && method !== 'HEAD') {
            Object.assign(headers, getCsrfHeaders());
            if (opts.body && typeof opts.body !== 'string') {
                headers['Content-Type'] = 'application/json';
                opts.body = JSON.stringify(opts.body);
            }
        }
        var guestToken = getGuestToken();
        if (guestToken) {
            headers['X-Support-Guest-Token'] = guestToken;
        }
        // Chi dung session cookie + CSRF cho HTTP fetch cung origin tranh kich hoat filter stateless va lech phien khihet han JWT
        if (opts.useTabAuth && tabAuthToken && !opts.skipTabAuth) {
            headers['Authorization'] = 'Bearer ' + tabAuthToken;
        }
        opts.headers = headers;

        return window.fetch(apiUrl(path), opts).then(function (res) {
            return res.text().then(function (txt) {
                var parsed = null;
                if (txt) {
                    try {
                        parsed = JSON.parse(txt);
                    } catch (e) {
                        parsed = { message: txt };
                    }
                }
                if (!res.ok) {
                    var msg = (parsed && (parsed.detail || parsed.description || parsed.message || parsed.title))
                        || ('HTTP ' + res.status);
                    var err = new Error(msg);
                    err.status = res.status;
                    err.payload = parsed;
                    throw err;
                }
                return parsed;
            });
        });
    }

    function escapeHtml(text) {
        if (text === null || text === undefined) return '';
        return String(text)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    function formatTime(isoString) {
        if (!isoString) return '';
        try {
            var dt = new Date(isoString);
            if (Number.isNaN(dt.getTime())) {
                return String(isoString).replace('T', ' ').substring(11, 16);
            }
            return dt.toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' });
        } catch (e) {
            return '';
        }
    }

    function formatDateTime(isoString) {
        if (!isoString) return '-';
        try {
            var dt = new Date(isoString);
            if (Number.isNaN(dt.getTime())) {
                return String(isoString).replace('T', ' ').substring(0, 16);
            }
            return dt.toLocaleString('vi-VN', {
                day: '2-digit',
                month: '2-digit',
                hour: '2-digit',
                minute: '2-digit'
            });
        } catch (e) {
            return String(isoString);
        }
    }

    function renderMessageRow(msg, viewerRole) {
        if (!msg) return '';
        if (msg.senderRole === 'SYSTEM' || msg.messageType === 'SYSTEM') {
            return '<div class="support-msg-row system" data-msg-id="' + escapeHtml(msg.id || '') + '">' +
                '<div class="support-msg-system-pill">' +
                '<i class="bi bi-info-circle me-1"></i>' + escapeHtml(msg.content) +
                ' <span class="ms-1 text-muted">(' + escapeHtml(formatTime(msg.createdAt)) + ')</span>' +
                '</div></div>';
        }

        var isMine = msg.senderRole === viewerRole;
        var rowCls = isMine ? 'mine' : 'other';
        var initial = (msg.senderName || 'U').trim().charAt(0).toUpperCase();
        var avatarCls = msg.senderRole === 'AGENT' ? 'support-msg-avatar agent' : 'support-msg-avatar';
        var avatarHtml = msg.senderAvatar
            ? '<img src="' + escapeHtml(msg.senderAvatar) + '" alt="' + escapeHtml(msg.senderName || '') + '">'
            : escapeHtml(initial);

        var roleTag = msg.senderRole === 'AGENT'
            ? '<span class="badge bg-primary-subtle text-primary" style="font-size:10px;">CSKH</span>'
            : '';

        var bubbleBody = escapeHtml(msg.content);
        if (msg.messageType === 'PRODUCT_REF') {
            var parts = String(msg.content || '').split('|');
            if (parts.length >= 2 && /^\d+$/.test(parts[0].trim())) {
                var prodId = parts[0].trim();
                var prodLabel = parts.slice(1).join('|').trim();
                bubbleBody = '<div class="d-flex flex-column gap-1">' +
                    '<span class="small opacity-75"><i class="bi bi-box-seam me-1"></i>Sản phẩm đính kèm</span>' +
                    '<a href="' + escapeHtml(apiUrl('/products/' + prodId)) + '" target="_blank" ' +
                    'style="font-weight:700;text-decoration:underline;color:inherit;">' +
                    escapeHtml(prodLabel) + ' <i class="bi bi-box-arrow-up-right ms-1"></i></a>' +
                    '</div>';
            }
        }

        return '<div class="support-msg-row ' + rowCls + '" data-msg-id="' + escapeHtml(msg.id || '') + '">' +
            '<div class="' + avatarCls + '">' + avatarHtml + '</div>' +
            '<div class="support-msg-body">' +
            '<div class="support-msg-sender"><span>' + escapeHtml(msg.senderName || 'Thành viên') + '</span>' + roleTag + '</div>' +
            '<div class="support-msg-bubble">' + bubbleBody + '</div>' +
            '<div class="support-msg-time">' + escapeHtml(formatTime(msg.createdAt)) + '</div>' +
            '</div>' +
            '</div>';
    }

    function createStompManager(options) {
        var opts = options || {};
        var stompClient = null;
        var connected = false;
        var subscriptions = {};
        var reconnectTimer = null;
        var destroyed = false;

        function setState(state) {
            if (typeof opts.onStateChange === 'function') {
                opts.onStateChange(state);
            }
        }

        function endpointUrl() {
            var params = [];
            var token = getGuestToken();
            if (token) {
                params.push('guestToken=' + encodeURIComponent(token));
            }
            if (tabAuthToken) {
                params.push('wsToken=' + encodeURIComponent(tabAuthToken));
            }
            var url = apiUrl('/ws-support');
            return params.length ? (url + '?' + params.join('&')) : url;
        }

        function connect(onReady) {
            if (destroyed) return;
            if (typeof window.SockJS === 'undefined' || typeof window.Stomp === 'undefined') {
                setState('offline');
                return;
            }
            if (connected && stompClient) {
                if (typeof onReady === 'function') onReady();
                return;
            }
            setState('connecting');
            var socket = new window.SockJS(endpointUrl());
            stompClient = window.Stomp.over(socket);
            stompClient.debug = null;
            stompClient.connect({}, function () {
                connected = true;
                setState('online');
                subscribe('ws_errors', '/user/queue/errors', function (payload) {
                    if (typeof opts.onError === 'function' && payload && payload.error) {
                        opts.onError(payload.error);
                    }
                });
                if (typeof opts.onConnected === 'function') {
                    opts.onConnected();
                }
                if (typeof onReady === 'function') {
                    onReady();
                }
            }, function () {
                connected = false;
                subscriptions = {};
                setState('connecting');
                if (!destroyed) {
                    clearTimeout(reconnectTimer);
                    reconnectTimer = setTimeout(function () {
                        connect();
                    }, 3000);
                }
            });
        }

        function subscribe(key, destination, handler) {
            if (!stompClient || !connected) return;
            if (subscriptions[key]) {
                try {
                    subscriptions[key].unsubscribe();
                } catch (e) {
                    // ignore
                }
            }
            subscriptions[key] = stompClient.subscribe(destination, function (frame) {
                if (!frame || !frame.body) return;
                try {
                    handler(JSON.parse(frame.body));
                } catch (e) {
                    // ignore malformed payload
                }
            });
        }

        function unsubscribe(key) {
            if (subscriptions[key]) {
                try {
                    subscriptions[key].unsubscribe();
                } catch (e) {
                    // ignore
                }
                delete subscriptions[key];
            }
        }

        function send(destination, payload) {
            if (!stompClient || !connected) return false;
            stompClient.send(destination, {}, JSON.stringify(payload || {}));
            return true;
        }

        function disconnect() {
            destroyed = true;
            clearTimeout(reconnectTimer);
            if (stompClient && connected) {
                try {
                    stompClient.disconnect(function () {});
                } catch (e) {
                    // ignore
                }
            }
            connected = false;
            subscriptions = {};
        }

        return {
            connect: connect,
            subscribe: subscribe,
            unsubscribe: unsubscribe,
            send: send,
            isConnected: function () { return connected; },
            disconnect: disconnect
        };
    }

    window.ShopSupportClient = {
        apiUrl: apiUrl,
        fetchJson: fetchJson,
        setTabAuthToken: setTabAuthToken,
        getTabAuthToken: getTabAuthToken,
        getGuestToken: getGuestToken,
        setGuestToken: setGuestToken,
        escapeHtml: escapeHtml,
        formatTime: formatTime,
        formatDateTime: formatDateTime,
        renderMessageRow: renderMessageRow,
        createStompManager: createStompManager
    };
})(window);
